package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.OpenAiConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.core.io.FileSystemResource;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.util.MultiValueMap;
import org.springframework.web.client.RestTemplate;

import org.springframework.http.client.SimpleClientHttpRequestFactory;

import java.io.BufferedReader;
import java.io.File;
import java.io.InputStreamReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
public class WhisperService {

    private static final Logger log = LoggerFactory.getLogger(WhisperService.class);
    private static final String AUDIO_DIR = System.getProperty("java.io.tmpdir") + "/mopo-audio/";
    private static final int MAX_AUDIO_DURATION_SECONDS = 600;

    private final OpenAiConfig openAiConfig;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public record TranscriptSegment(double startTime, double endTime, String text) {}

    public WhisperService(OpenAiConfig openAiConfig, ObjectMapper objectMapper) {
        this.openAiConfig = openAiConfig;
        this.objectMapper = objectMapper;

        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(15_000);
        factory.setReadTimeout(120_000);
        this.restTemplate = new RestTemplate(factory);

        new File(AUDIO_DIR).mkdirs();
    }

    public boolean isAvailable() {
        return openAiConfig.isConfigured();
    }

    /**
     * Extract audio from a video file using FFmpeg, then transcribe via OpenAI Whisper API.
     * Returns timestamped transcript segments.
     */
    public List<TranscriptSegment> transcribe(String videoPath) throws IOException, InterruptedException {
        if (!openAiConfig.isConfigured()) {
            log.info("OpenAI not configured, skipping Whisper transcription");
            return List.of();
        }

        String audioPath = extractAudio(videoPath);
        try {
            return callWhisperApi(audioPath);
        } finally {
            new File(audioPath).delete();
        }
    }

    /**
     * Extract audio track from video as MP3 (small enough for API upload, max 25MB).
     */
    String extractAudio(String videoPath) throws IOException, InterruptedException {
        String audioPath = AUDIO_DIR + UUID.randomUUID() + ".mp3";

        ProcessBuilder pb = new ProcessBuilder(
            "ffmpeg", "-y",
            "-i", videoPath,
            "-t", String.valueOf(MAX_AUDIO_DURATION_SECONDS),
            "-vn",
            "-acodec", "libmp3lame",
            "-ar", "16000",
            "-ac", "1",
            "-b:a", "64k",
            audioPath
        );
        pb.redirectErrorStream(true);
        Process process = pb.start();

        try (BufferedReader reader = new BufferedReader(new InputStreamReader(process.getInputStream()))) {
            while (reader.readLine() != null) { /* consume output */ }
        }

        int exitCode = process.waitFor();
        if (exitCode != 0) {
            throw new IOException("FFmpeg audio extraction failed with exit code: " + exitCode);
        }

        File audioFile = new File(audioPath);
        if (!audioFile.exists() || audioFile.length() == 0) {
            throw new IOException("Audio extraction produced no output");
        }

        log.info("Extracted audio: {} ({} KB)", audioPath, audioFile.length() / 1024);
        return audioPath;
    }

    /**
     * Call OpenAI Whisper API with the audio file and parse timestamped segments.
     */
    List<TranscriptSegment> callWhisperApi(String audioPath) throws IOException {
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.MULTIPART_FORM_DATA);
        headers.setBearerAuth(openAiConfig.getApiKey());

        MultiValueMap<String, Object> body = new LinkedMultiValueMap<>();
        body.add("file", new FileSystemResource(new File(audioPath)));
        body.add("model", openAiConfig.getWhisperModel());
        body.add("response_format", "verbose_json");
        body.add("timestamp_granularities[]", "segment");

        HttpEntity<MultiValueMap<String, Object>> entity = new HttpEntity<>(body, headers);

        try {
            ResponseEntity<String> response = restTemplate.exchange(
                openAiConfig.getApiUrl(), HttpMethod.POST, entity, String.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                return parseWhisperResponse(response.getBody());
            }

            log.warn("Whisper API returned non-success status: {}", response.getStatusCode());
        } catch (Exception e) {
            log.error("Whisper API call failed: {}", e.getMessage());
        }

        return List.of();
    }

    List<TranscriptSegment> parseWhisperResponse(String responseBody) throws IOException {
        List<TranscriptSegment> segments = new ArrayList<>();
        JsonNode root = objectMapper.readTree(responseBody);
        JsonNode segmentsNode = root.path("segments");

        if (segmentsNode.isArray()) {
            for (JsonNode seg : segmentsNode) {
                double start = seg.path("start").asDouble(0);
                double end = seg.path("end").asDouble(0);
                String text = seg.path("text").asText("").trim();
                if (!text.isEmpty()) {
                    segments.add(new TranscriptSegment(start, end, text));
                }
            }
        }

        log.info("Whisper transcribed {} segments", segments.size());
        return segments;
    }
}
