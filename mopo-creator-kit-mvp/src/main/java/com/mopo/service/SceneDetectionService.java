package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Detects scene changes in video files using FFmpeg's scene detection filter.
 * Scene changes indicate visually significant moments - cuts, transitions, action peaks.
 */
@Service
public class SceneDetectionService {

    private static final Logger log = LoggerFactory.getLogger(SceneDetectionService.class);
    private static final double DEFAULT_THRESHOLD = 0.35;
    private static final Pattern PTS_TIME_PATTERN = Pattern.compile("pts_time:([\\d.]+)");
    private static final Pattern SCENE_SCORE_PATTERN = Pattern.compile("scene_score=([\\d.]+)");

    public record SceneChange(double timestamp, double score) {}

    /**
     * Detect scene changes using FFmpeg's select filter with showinfo metadata.
     * Returns timestamps sorted chronologically.
     */
    public List<SceneChange> detectScenes(String videoPath) throws IOException, InterruptedException {
        return detectScenes(videoPath, DEFAULT_THRESHOLD);
    }

    public List<SceneChange> detectScenes(String videoPath, double threshold) throws IOException, InterruptedException {
        log.info("Running scene detection on: {} (threshold={})", videoPath, threshold);

        ProcessBuilder pb = new ProcessBuilder(
            "ffmpeg", "-i", videoPath,
            "-vf", "select='gt(scene," + threshold + ")',metadata=print:file=-",
            "-an", "-f", "null", "-"
        );
        pb.redirectErrorStream(true);
        Process process = pb.start();

        List<SceneChange> scenes = new ArrayList<>();
        double lastPtsTime = -1;

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.contains("pts_time")) {
                    Matcher ptsMatcher = PTS_TIME_PATTERN.matcher(line);
                    if (ptsMatcher.find()) {
                        lastPtsTime = Double.parseDouble(ptsMatcher.group(1));
                    }
                }
                if (line.contains("lavfi.scene_score") && lastPtsTime >= 0) {
                    Matcher scoreMatcher = SCENE_SCORE_PATTERN.matcher(line);
                    double score = scoreMatcher.find() ? Double.parseDouble(scoreMatcher.group(1)) : threshold;
                    scenes.add(new SceneChange(lastPtsTime, score));
                    lastPtsTime = -1;
                }
            }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0 && scenes.isEmpty()) {
            log.warn("FFmpeg scene detection exited with code {} and found no scenes", exitCode);
        }

        log.info("Detected {} scene changes", scenes.size());
        return scenes;
    }

    /**
     * Get video duration in seconds using ffprobe.
     */
    public double getVideoDuration(String videoPath) throws IOException, InterruptedException {
        ProcessBuilder pb = new ProcessBuilder(
            "ffprobe", "-v", "quiet",
            "-show_entries", "format=duration",
            "-of", "csv=p=0",
            videoPath
        );
        pb.redirectErrorStream(true);
        Process process = pb.start();

        String output;
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            output = reader.readLine();
        }

        process.waitFor();

        if (output != null && !output.isBlank()) {
            try {
                return Double.parseDouble(output.trim());
            } catch (NumberFormatException e) {
                log.warn("Could not parse video duration: {}", output);
            }
        }
        return 0;
    }
}
