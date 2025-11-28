package com.mopo.service;

import com.mopo.entity.InstagramToken;
import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.entity.User;
import com.mopo.repository.SupercutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Service
public class SupercutService {

    private static final Logger logger = LoggerFactory.getLogger(SupercutService.class);
    private static final String OUTPUT_DIR = System.getProperty("java.io.tmpdir") + "/mopo-supercuts/";

    private final SupercutRepository supercutRepository;
    private final InstagramService instagramService;

    public SupercutService(SupercutRepository supercutRepository, InstagramService instagramService) {
        this.supercutRepository = supercutRepository;
        this.instagramService = instagramService;
        
        // Create output directory if it doesn't exist
        File dir = new File(OUTPUT_DIR);
        if (!dir.exists()) {
            dir.mkdirs();
        }
    }

    @Transactional
    public Supercut createSupercut(String title, String sourceVideoUrl, Integer startTimeSeconds, 
                                    Integer endTimeSeconds, Promotion promotion) {
        Supercut supercut = new Supercut(title, sourceVideoUrl, startTimeSeconds, endTimeSeconds);
        supercut.setPromotion(promotion);
        return supercutRepository.save(supercut);
    }

    @Transactional
    public Supercut processSupercut(Long supercutId) {
        Supercut supercut = supercutRepository.findById(supercutId)
            .orElseThrow(() -> new IllegalArgumentException("Supercut not found: " + supercutId));
        
        supercut.setStatus(SupercutStatus.PROCESSING);
        supercut.setErrorMessage(null); // Clear previous error
        supercutRepository.save(supercut);

        try {
            // Check if FFmpeg is available first
            if (!isFFmpegAvailable()) {
                throw new IOException("FFmpeg is not installed or not accessible. Please install FFmpeg to enable video processing.");
            }
            
            String outputPath = processVideoWithFFmpeg(
                supercut.getSourceVideoUrl(),
                supercut.getStartTimeSeconds(),
                supercut.getEndTimeSeconds()
            );
            
            supercut.setProcessedVideoUrl(outputPath);
            supercut.setStatus(SupercutStatus.READY);
            supercut.setErrorMessage(null);
        } catch (Exception e) {
            logger.error("Failed to process supercut: {}", supercutId, e);
            supercut.setStatus(SupercutStatus.FAILED);
            supercut.setErrorMessage(getDetailedErrorMessage(e));
        }
        
        return supercutRepository.save(supercut);
    }

    private String getDetailedErrorMessage(Exception e) {
        String message = e.getMessage();
        if (message == null || message.isEmpty()) {
            message = e.getClass().getSimpleName();
        }
        
        // Provide user-friendly error messages
        if (message.contains("FFmpeg process failed with exit code")) {
            return "Video processing failed. Please check that the video URL is accessible and in a supported format (MP4, MOV, WebM).";
        } else if (message.contains("FFmpeg is not installed")) {
            return message;
        } else if (message.contains("Connection refused") || message.contains("UnknownHostException")) {
            return "Could not access the video URL. Please verify the URL is correct and publicly accessible.";
        } else if (message.contains("No such file")) {
            return "The source video file could not be found. Please verify the URL is correct.";
        }
        return "Video cut failed: " + message;
    }

    private String processVideoWithFFmpeg(String inputUrl, Integer startSeconds, Integer endSeconds) 
            throws IOException, InterruptedException {
        String outputFileName = UUID.randomUUID().toString() + ".mp4";
        String outputPath = OUTPUT_DIR + outputFileName;
        
        // Format time as HH:MM:SS
        String startTime = formatTime(startSeconds);
        int duration = endSeconds - startSeconds;
        
        // Build FFmpeg command for creating supercut
        // -ss: seek to start position
        // -t: duration
        // -c:v libx264: video codec
        // -c:a aac: audio codec
        // -vf scale: resize for Instagram Reels (1080x1920 or 1080x1350)
        ProcessBuilder pb = new ProcessBuilder(
            "ffmpeg",
            "-y",                           // Overwrite output
            "-i", inputUrl,                 // Input file/URL
            "-ss", startTime,               // Start time
            "-t", String.valueOf(duration), // Duration
            "-c:v", "libx264",              // Video codec
            "-c:a", "aac",                  // Audio codec
            "-preset", "fast",              // Encoding speed
            "-crf", "23",                   // Quality (lower = better)
            "-vf", "scale=1080:-2",         // Scale width to 1080, maintain aspect ratio
            outputPath
        );
        
        pb.redirectErrorStream(true);
        Process process = pb.start();
        
        // Read output for debugging
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                logger.debug("FFmpeg: {}", line);
            }
        }
        
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("FFmpeg process failed with exit code: " + exitCode);
        }
        
        return outputPath;
    }

    private String formatTime(Integer seconds) {
        int hours = seconds / 3600;
        int minutes = (seconds % 3600) / 60;
        int secs = seconds % 60;
        return String.format("%02d:%02d:%02d", hours, minutes, secs);
    }

    @Transactional
    public Supercut publishToInstagram(Long supercutId, User user, String caption) {
        Supercut supercut = supercutRepository.findById(supercutId)
            .orElseThrow(() -> new IllegalArgumentException("Supercut not found: " + supercutId));
        
        if (supercut.getStatus() != SupercutStatus.READY) {
            throw new IllegalStateException("Supercut is not ready for publishing");
        }

        InstagramToken token = instagramService.getTokenForUser(user)
            .orElseThrow(() -> new IllegalStateException("User is not connected to Instagram"));

        try {
            // The video URL must be publicly accessible for Instagram API
            // Local file paths will not work - in production, upload to a CDN first
            String videoUrl = supercut.getProcessedVideoUrl();
            
            // Validate that the URL is publicly accessible (not a local file path)
            if (videoUrl == null || videoUrl.startsWith("/") || videoUrl.startsWith("file:")) {
                throw new IllegalStateException(
                    "Video must be uploaded to a publicly accessible URL for Instagram publishing. " +
                    "Local file paths are not supported. Consider uploading to a CDN or cloud storage."
                );
            }
            
            // Create media container
            String containerId = instagramService.createMediaContainer(token, videoUrl, caption);
            
            // Wait for Instagram to process the video (poll status)
            waitForMediaProcessing(token, containerId);
            
            // Publish the media
            String postId = instagramService.publishMedia(token, containerId);
            
            supercut.setInstagramPostId(postId);
            supercut.setStatus(SupercutStatus.PUBLISHED);
            supercut.setPublishedAt(LocalDateTime.now());
            
            return supercutRepository.save(supercut);
        } catch (Exception e) {
            logger.error("Failed to publish supercut to Instagram: {}", supercutId, e);
            throw new RuntimeException("Failed to publish to Instagram: " + e.getMessage(), e);
        }
    }

    private void waitForMediaProcessing(InstagramToken token, String containerId) throws InterruptedException {
        int maxAttempts = 30;
        int attempts = 0;
        
        while (attempts < maxAttempts) {
            String status = instagramService.getMediaStatus(token, containerId);
            
            if ("FINISHED".equals(status)) {
                return;
            } else if ("ERROR".equals(status)) {
                throw new RuntimeException("Instagram media processing failed");
            }
            
            // Wait 2 seconds before checking again
            Thread.sleep(2000);
            attempts++;
        }
        
        throw new RuntimeException("Timeout waiting for Instagram media processing");
    }

    public Optional<Supercut> findById(Long id) {
        return supercutRepository.findById(id);
    }

    public List<Supercut> findByPromotionId(Long promotionId) {
        return supercutRepository.findByPromotionIdOrderByCreatedAtDesc(promotionId);
    }

    public List<Supercut> findAll() {
        return supercutRepository.findAll();
    }

    @Transactional
    public void deleteSupercut(Long id) {
        Supercut supercut = supercutRepository.findById(id).orElse(null);
        if (supercut != null && supercut.getProcessedVideoUrl() != null) {
            try {
                Files.deleteIfExists(Path.of(supercut.getProcessedVideoUrl()));
            } catch (IOException e) {
                logger.warn("Failed to delete processed video file: {}", supercut.getProcessedVideoUrl(), e);
            }
        }
        supercutRepository.deleteById(id);
    }

    public boolean isFFmpegAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("ffmpeg", "-version");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
            // Consume output to prevent process from hanging
            try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
                while (reader.readLine() != null) {
                    // Discard output
                }
            }
            
            int exitCode = process.waitFor();
            return exitCode == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
