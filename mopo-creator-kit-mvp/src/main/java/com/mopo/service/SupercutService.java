package com.mopo.service;

import com.mopo.entity.InstagramToken;
import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.entity.User;
import com.mopo.repository.SupercutRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.core.io.Resource;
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
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Service
public class SupercutService {

    private static final Logger logger = LoggerFactory.getLogger(SupercutService.class);
    private final SupercutRepository supercutRepository;
    private final InstagramService instagramService;
    private final SupercutStoragePort storage;

    public SupercutService(SupercutRepository supercutRepository, InstagramService instagramService,
                           SupercutStoragePort storage) {
        this.supercutRepository = supercutRepository;
        this.instagramService = instagramService;
        this.storage = storage;
    }
    // YouTube URL patterns
    private static final Pattern YOUTUBE_PATTERN = Pattern.compile(
        "(?:https?://)?(?:www\\.)?(?:youtube\\.com/watch\\?v=|youtu\\.be/)([a-zA-Z0-9_-]{11})"
    );

    /**
     * Check if a URL is a YouTube URL
     */
    public boolean isYouTubeUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        return YOUTUBE_PATTERN.matcher(url).find();
    }

    /**
     * Extract YouTube video ID from URL
     */
    public String extractYouTubeVideoId(String url) {
        if (url == null) return null;
        Matcher matcher = YOUTUBE_PATTERN.matcher(url);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return null;
    }

    /**
     * Download YouTube video using yt-dlp
     * Returns the path to the downloaded video
     */
    public String downloadYouTubeVideo(String youtubeUrl) throws IOException, InterruptedException {
        if (!isYtDlpAvailable()) {
            throw new IOException("yt-dlp is not installed. Please install yt-dlp to download YouTube videos.");
        }

        // Validate and extract video ID to prevent command injection
        String videoId = extractYouTubeVideoId(youtubeUrl);
        if (videoId == null) {
            throw new IllegalArgumentException("Invalid YouTube URL: " + youtubeUrl);
        }
        
        // Additional validation: video ID should only contain alphanumeric, underscore, and dash
        if (!videoId.matches("^[a-zA-Z0-9_-]{11}$")) {
            throw new IllegalArgumentException("Invalid YouTube video ID format");
        }

        String outputPath = storage.downloadPath(videoId + ".mp4").toString();
        
        // Check if already downloaded
        File existingFile = new File(outputPath);
        if (existingFile.exists() && existingFile.length() > 0) {
            logger.info("YouTube video already downloaded: {}", outputPath);
            return outputPath;
        }

        logger.info("Downloading YouTube video with ID: {}", videoId);

        // Construct a sanitized URL from the validated video ID to prevent injection
        String sanitizedUrl = "https://www.youtube.com/watch?v=" + videoId;

        // Use yt-dlp to download the video
        ProcessBuilder pb = new ProcessBuilder(
            "yt-dlp",
            "-f", "best[ext=mp4]/best",  // Best quality MP4
            "--no-playlist",              // Single video only
            "-o", outputPath,             // Output path
            sanitizedUrl                  // Use sanitized URL, not raw user input
        );
        
        pb.redirectErrorStream(true);
        Process process = pb.start();
        
        StringBuilder output = new StringBuilder();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                logger.debug("yt-dlp: {}", line);
                output.append(line).append("\n");
            }
        }
        
        int exitCode = process.waitFor();
        if (exitCode != 0) {
            logger.error("yt-dlp failed: {}", output);
            throw new IOException("Failed to download YouTube video. yt-dlp exit code: " + exitCode);
        }
        
        // Verify download
        File downloadedFile = new File(outputPath);
        if (!downloadedFile.exists() || downloadedFile.length() == 0) {
            throw new IOException("YouTube video download failed - file not created");
        }
        
        logger.info("YouTube video downloaded successfully: {}", outputPath);
        return outputPath;
    }

    /**
     * Check if yt-dlp is available
     */
    public boolean isYtDlpAvailable() {
        try {
            ProcessBuilder pb = new ProcessBuilder("yt-dlp", "--version");
            pb.redirectErrorStream(true);
            Process process = pb.start();
            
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
            
            String inputUrl = supercut.getSourceVideoUrl();
            
            // If it's a YouTube URL, download the video first
            if (isYouTubeUrl(inputUrl)) {
                if (!isYtDlpAvailable()) {
                    throw new IOException("yt-dlp is not installed. Please install yt-dlp to process YouTube videos.");
                }
                inputUrl = downloadYouTubeVideo(inputUrl);
            }
            
            String outputPath = processVideoWithFFmpeg(
                inputUrl,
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
        } else if (message.contains("yt-dlp is not installed")) {
            return "yt-dlp is required to download YouTube videos. Please install yt-dlp on the server.";
        } else if (message.contains("Failed to download YouTube video")) {
            return "Could not download the YouTube video. Please check if the video is available and not restricted.";
        } else if (message.contains("Invalid YouTube URL")) {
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
        String outputPath = storage.renderedVideoPath(outputFileName).toString();
        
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

    /**
     * Resolve the processed MP4 on disk for secure streaming to the browser.
     * Rejects paths outside the storage port's rendered-video directory to
     * prevent path traversal.
     * Remote URLs are not returned here — the UI should use the URL directly.
     */
    public Optional<Resource> getProcessedVideoResource(Long supercutId) {
        Optional<Supercut> opt = supercutRepository.findById(supercutId);
        if (opt.isEmpty()) {
            return Optional.empty();
        }
        String stored = opt.get().getProcessedVideoUrl();
        if (stored == null || stored.isBlank()) {
            return Optional.empty();
        }
        if (stored.startsWith("http://") || stored.startsWith("https://")) {
            return Optional.empty();
        }
        Path baseDir = storage.renderedVideoDirectory().toAbsolutePath().normalize();
        Path filePath = Path.of(stored).toAbsolutePath().normalize();
        if (!filePath.startsWith(baseDir)) {
            logger.warn("Blocked processed video path outside output dir for supercut {}: {}", supercutId, stored);
            return Optional.empty();
        }
        if (!Files.isRegularFile(filePath)) {
            logger.warn("Processed video file missing for supercut {}: {}", supercutId, filePath);
            return Optional.empty();
        }
        return Optional.of(new FileSystemResource(filePath));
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
        if (supercut == null) {
            // BR-6: deleting a missing supercut used to throw
            // EmptyResultDataAccessException from deleteById, which the
            // controller turned into a 500. A missing id is a 404.
            throw new IllegalArgumentException("Supercut not found: " + id);
        }
        if (supercut.getProcessedVideoUrl() != null) {
            try {
                Files.deleteIfExists(Path.of(supercut.getProcessedVideoUrl()));
            } catch (IOException e) {
                logger.warn("Failed to delete processed video file: {}", supercut.getProcessedVideoUrl(), e);
            }
        }
        supercutRepository.deleteById(id);
        // BR-6: verify the row is actually gone — a silent no-op delete
        // must surface as an error, never as a false 200 "deleted".
        supercutRepository.flush();
        if (supercutRepository.existsById(id)) {
            throw new IllegalStateException("Failed to delete supercut: " + id);
        }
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
