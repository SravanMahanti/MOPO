package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.AiTierConfig;
import com.mopo.config.ClaudeConfig;
import com.mopo.entity.AiFeature;
import com.mopo.entity.ClipSuggestion;
import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.repository.ClipSuggestionRepository;
import com.mopo.repository.PromotionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Orchestrates Whisper speech-to-text, FFmpeg scene detection, and Claude AI
 * to suggest the best clip segments from a video for Instagram Reels.
 */
@Service
public class SmartSupercutService {

    private static final Logger log = LoggerFactory.getLogger(SmartSupercutService.class);

    private final WhisperService whisperService;
    private final SceneDetectionService sceneDetectionService;
    private final AiProviderService aiProviderService;
    private final ClaudeConfig claudeConfig;
    private final SupercutService supercutService;
    private final ClipSuggestionRepository clipSuggestionRepository;
    private final PromotionRepository promotionRepository;
    private final ObjectMapper objectMapper;
    private final AiTierConfig aiTierConfig;
    private final AiUsageMeteringService meteringService;

    public SmartSupercutService(WhisperService whisperService,
                                 SceneDetectionService sceneDetectionService,
                                 AiProviderService aiProviderService,
                                 ClaudeConfig claudeConfig,
                                 SupercutService supercutService,
                                 ClipSuggestionRepository clipSuggestionRepository,
                                 PromotionRepository promotionRepository,
                                 ObjectMapper objectMapper,
                                 AiTierConfig aiTierConfig,
                                 AiUsageMeteringService meteringService) {
        this.whisperService = whisperService;
        this.sceneDetectionService = sceneDetectionService;
        this.aiProviderService = aiProviderService;
        this.claudeConfig = claudeConfig;
        this.supercutService = supercutService;
        this.clipSuggestionRepository = clipSuggestionRepository;
        this.promotionRepository = promotionRepository;
        this.objectMapper = objectMapper;
        this.aiTierConfig = aiTierConfig;
        this.meteringService = meteringService;
    }

    /**
     * Full AI analysis pipeline: download video → scene detection → Whisper transcription → Claude analysis.
     * Returns persisted clip suggestions ranked by confidence.
     *
     * <p>Without a user (legacy callers) there is no metering: the caller is
     * responsible for enforcing the cap. With a user, the monthly AI cap is
     * checked before any provider call is spent, and one unit is recorded
     * only when a real provider actually returns usable suggestions —
     * heuristic fallbacks record nothing. YouTube downloads are NOT metered
     * here: downloading is gated by the yt-dlp policy decision (open),
     * not by the AI cap.</p>
     */
    public List<ClipSuggestion> analyzeAndSuggest(String videoUrl, Long promotionId) {
        return analyzeAndSuggest(videoUrl, promotionId, null);
    }

    public List<ClipSuggestion> analyzeAndSuggest(String videoUrl, Long promotionId, User user) {
        try {
            String videoPath = resolveVideoPath(videoUrl);

            double duration = 0;
            List<SceneDetectionService.SceneChange> scenes = List.of();
            List<WhisperService.TranscriptSegment> transcript = List.of();

            if (supercutService.isFFmpegAvailable()) {
                try {
                    duration = sceneDetectionService.getVideoDuration(videoPath);
                    scenes = sceneDetectionService.detectScenes(videoPath);
                } catch (Exception e) {
                    log.warn("Scene detection failed: {}", e.getMessage());
                }
            }

            if (whisperService.isAvailable() && supercutService.isFFmpegAvailable()) {
                try {
                    transcript = whisperService.transcribe(videoPath);
                } catch (Exception e) {
                    log.warn("Whisper transcription failed: {}", e.getMessage());
                }
            }

            List<ClipSuggestion> suggestions;
            if (aiProviderService.isAnyProviderConfigured()) {
                // Fail fast on the monthly cap before spending provider budget.
                // Heuristic-only runs (no provider configured) are free and
                // are never capped or recorded.
                if (user != null) {
                    meteringService.requireAllowance(user, AiFeature.SUPERCUT_ANALYSIS);
                }
                suggestions = buildAiSuggestions(videoUrl, scenes, transcript, duration);
                if (user != null && !suggestions.isEmpty()) {
                    meteringService.recordUsage(user, AiFeature.SUPERCUT_ANALYSIS, defaultAiTier());
                }
            } else if (!scenes.isEmpty()) {
                suggestions = buildHeuristicSuggestions(videoUrl, scenes, transcript, duration);
            } else {
                suggestions = List.of();
            }

            if (suggestions.isEmpty()) {
                suggestions = buildFallbackSuggestions(videoUrl, duration);
            }

            Promotion promotion = promotionId != null
                    ? promotionRepository.findById(promotionId).orElse(null) : null;

            for (ClipSuggestion s : suggestions) {
                s.setPromotion(promotion);
            }

            return clipSuggestionRepository.saveAll(suggestions);

        } catch (ResponseStatusException e) {
            // The metering cap (429) must propagate, not become a fallback:
            // a capped user must see the cap, not silent heuristic clips.
            throw e;
        } catch (Exception e) {
            log.error("Smart supercut analysis failed: {}", e.getMessage(), e);
            return buildFallbackSuggestions(videoUrl, 0);
        }
    }

    private String resolveVideoPath(String videoUrl) throws Exception {
        if (supercutService.isYouTubeUrl(videoUrl)) {
            if (!supercutService.isYtDlpAvailable()) {
                throw new IllegalStateException("yt-dlp is required to analyze YouTube videos");
            }
            return supercutService.downloadYouTubeVideo(videoUrl);
        }
        return videoUrl;
    }

    /**
     * Use Claude AI to analyze scene changes + transcript and suggest optimal clips.
     */
    List<ClipSuggestion> buildAiSuggestions(String videoUrl,
                                             List<SceneDetectionService.SceneChange> scenes,
                                             List<WhisperService.TranscriptSegment> transcript,
                                             double videoDuration) {

        String systemPrompt = """
            You are an expert film editor and social media strategist specializing in \
            creating viral short-form video content for Instagram Reels, TikTok, and YouTube Shorts.

            Given video analysis data (scene changes with timestamps and a speech transcript), \
            identify the BEST clip segments for Instagram Reels.

            CLIP SELECTION RULES:
            1. Each clip MUST be between 5 and 60 seconds. 15-30 seconds is ideal for Reels.
            2. Clips MUST start and end at natural scene boundaries whenever possible — \
               use the scene change timestamps as cut points.
            3. NEVER start or end a clip mid-sentence. Align with transcript segment boundaries.
            4. Prioritize segments with: impactful dialogue, emotional peaks, action sequences, \
               or visually striking moments (high density of scene changes).
            5. The FIRST 3 SECONDS of each clip must be a strong hook — visual impact or powerful \
               dialogue that stops a viewer from scrolling.
            6. Suggest 3-5 clips, ranked by engagement potential.
            7. Prefer variety: include at least one dialogue moment and one visual-action moment.

            For each suggestion, provide:
            - start_time: start timestamp in seconds (integer)
            - end_time: end timestamp in seconds (integer)
            - title: short catchy title for the clip (max 6 words)
            - description: 1-2 sentences explaining why this clip will perform well
            - transcript: the key dialogue in this segment (if any, otherwise empty string)
            - confidence: 0.0-1.0 engagement potential score
            - clip_type: one of DIALOGUE_PEAK, VISUAL_PEAK, EMOTIONAL_MOMENT, ACTION_SEQUENCE, OPENING_HOOK

            Respond ONLY with a JSON array. No markdown, no explanation, no wrapper text.
            Example: [{"start_time":5,"end_time":20,"title":"Epic Entrance","description":"Strong visual hook with rapid scene cuts and dramatic dialogue.","transcript":"This is our moment.","confidence":0.92,"clip_type":"VISUAL_PEAK"}]
            """;

        StringBuilder userMessage = new StringBuilder();
        userMessage.append("Video duration: ").append(String.format("%.1f", videoDuration)).append(" seconds\n\n");

        if (!scenes.isEmpty()) {
            userMessage.append("Scene changes detected at (timestamp, intensity score):\n");
            for (var sc : scenes) {
                userMessage.append(String.format("  %.1fs (score: %.3f)\n", sc.timestamp(), sc.score()));
            }
            userMessage.append("\n");
        }

        if (!transcript.isEmpty()) {
            userMessage.append("Transcript segments:\n");
            for (var seg : transcript) {
                userMessage.append(String.format("  [%.1fs - %.1fs] %s\n", seg.startTime(), seg.endTime(), seg.text()));
            }
        } else {
            userMessage.append("No transcript available (no speech detected or Whisper not configured).\n");
        }

        Optional<String> response = aiProviderService.sendMessage(systemPrompt, userMessage.toString());
        if (response.isEmpty()) {
            return List.of();
        }

        return parseAiSuggestions(videoUrl, response.get(), transcript);
    }

    List<ClipSuggestion> parseAiSuggestions(String videoUrl, String aiResponse,
                                             List<WhisperService.TranscriptSegment> transcript) {
        List<ClipSuggestion> suggestions = new ArrayList<>();
        try {
            String cleaned = aiResponse.trim();
            int start = cleaned.indexOf('[');
            int end = cleaned.lastIndexOf(']');
            if (start >= 0 && end > start) {
                cleaned = cleaned.substring(start, end + 1);
            }

            JsonNode array = objectMapper.readTree(cleaned);
            if (array.isArray()) {
                for (JsonNode node : array) {
                    int startTime = node.path("start_time").asInt(0);
                    int endTime = node.path("end_time").asInt(30);
                    String title = node.path("title").asText("Suggested Clip");
                    String description = node.path("description").asText("");
                    String clipTranscript = node.path("transcript").asText("");
                    double confidence = node.path("confidence").asDouble(0.5);
                    String clipType = node.path("clip_type").asText("VISUAL_PEAK");

                    if (clipTranscript.isEmpty() && !transcript.isEmpty()) {
                        clipTranscript = getTranscriptForRange(transcript, startTime, endTime);
                    }

                    suggestions.add(new ClipSuggestion(
                        videoUrl, startTime, endTime, title, description,
                        clipTranscript, confidence, clipType
                    ));
                }
            }
        } catch (Exception e) {
            log.error("Failed to parse AI suggestions: {}", e.getMessage());
        }
        return suggestions;
    }

    /**
     * Heuristic-based suggestions when Claude is unavailable but scene data exists.
     * Clusters scene changes and picks the densest regions.
     */
    List<ClipSuggestion> buildHeuristicSuggestions(String videoUrl,
                                                    List<SceneDetectionService.SceneChange> scenes,
                                                    List<WhisperService.TranscriptSegment> transcript,
                                                    double videoDuration) {
        List<ClipSuggestion> suggestions = new ArrayList<>();

        if (scenes.size() < 2) {
            return suggestions;
        }

        // Strategy: find windows with the highest density of scene changes
        int clipDuration = 15;
        double bestScore = -1;
        double secondBestScore = -1;
        double thirdBestScore = -1;
        double bestStart = 0, secondStart = -1, thirdStart = -1;

        for (double windowStart = 0; windowStart < videoDuration - clipDuration; windowStart += 2) {
            double windowEnd = windowStart + clipDuration;
            double score = 0;
            for (var sc : scenes) {
                if (sc.timestamp() >= windowStart && sc.timestamp() < windowEnd) {
                    score += sc.score();
                }
            }
            if (score > bestScore) {
                thirdBestScore = secondBestScore;
                thirdStart = secondStart;
                secondBestScore = bestScore;
                secondStart = bestStart;
                bestScore = score;
                bestStart = windowStart;
            } else if (score > secondBestScore && Math.abs(windowStart - bestStart) > clipDuration) {
                thirdBestScore = secondBestScore;
                thirdStart = secondStart;
                secondBestScore = score;
                secondStart = windowStart;
            } else if (score > thirdBestScore
                       && Math.abs(windowStart - bestStart) > clipDuration
                       && (secondStart < 0 || Math.abs(windowStart - secondStart) > clipDuration)) {
                thirdBestScore = score;
                thirdStart = windowStart;
            }
        }

        if (bestScore > 0) {
            suggestions.add(buildHeuristicClip(videoUrl, bestStart, clipDuration, transcript,
                    "Action Peak", "Highest visual intensity segment", bestScore, "VISUAL_PEAK"));
        }
        if (secondBestScore > 0 && secondStart >= 0) {
            suggestions.add(buildHeuristicClip(videoUrl, secondStart, clipDuration, transcript,
                    "Dynamic Moment", "High visual activity region", secondBestScore, "ACTION_SEQUENCE"));
        }
        if (thirdBestScore > 0 && thirdStart >= 0) {
            suggestions.add(buildHeuristicClip(videoUrl, thirdStart, clipDuration, transcript,
                    "Key Scene", "Notable scene transition cluster", thirdBestScore, "EMOTIONAL_MOMENT"));
        }

        // Add an opening hook if not already covered
        if (suggestions.stream().noneMatch(s -> s.getStartTimeSeconds() < 5)) {
            int hookEnd = (int) Math.min(15, videoDuration);
            if (hookEnd > 3) {
                suggestions.add(new ClipSuggestion(videoUrl, 0, hookEnd,
                        "Opening Hook", "The first seconds often make the strongest hook for Reels",
                        getTranscriptForRange(transcript, 0, hookEnd), 0.7, "OPENING_HOOK"));
            }
        }

        return suggestions;
    }

    private ClipSuggestion buildHeuristicClip(String videoUrl, double start, int duration,
                                               List<WhisperService.TranscriptSegment> transcript,
                                               String title, String description,
                                               double score, String clipType) {
        int startSec = (int) start;
        int endSec = startSec + duration;
        double confidence = Math.min(1.0, score / 2.0);
        String clipTranscript = getTranscriptForRange(transcript, startSec, endSec);
        return new ClipSuggestion(videoUrl, startSec, endSec, title, description,
                clipTranscript, confidence, clipType);
    }

    /**
     * Fallback when no tools are available: suggest standard clip positions.
     */
    List<ClipSuggestion> buildFallbackSuggestions(String videoUrl, double videoDuration) {
        List<ClipSuggestion> suggestions = new ArrayList<>();
        int dur = videoDuration > 0 ? (int) videoDuration : 120;

        suggestions.add(new ClipSuggestion(videoUrl, 0, Math.min(15, dur),
                "Opening Hook", "Start of the video — strongest first impression for Reels",
                null, 0.6, "OPENING_HOOK"));

        if (dur > 30) {
            int mid = dur / 2;
            suggestions.add(new ClipSuggestion(videoUrl, mid - 7, Math.min(mid + 8, dur),
                    "Mid-Video Highlight", "Center of the video often contains key moments",
                    null, 0.5, "EMOTIONAL_MOMENT"));
        }

        if (dur > 45) {
            int climax = (int) (dur * 0.75);
            suggestions.add(new ClipSuggestion(videoUrl, climax - 7, Math.min(climax + 8, dur),
                    "Climax Segment", "Three-quarter mark typically has climactic content",
                    null, 0.5, "ACTION_SEQUENCE"));
        }

        return suggestions;
    }

    /** The AI tier a supercut analysis is billed at: the configured default tier. */
    private AiProviderService.AiTier defaultAiTier() {
        try {
            return AiProviderService.AiTier.valueOf(aiTierConfig.getDefaultTier().toUpperCase());
        } catch (Exception e) {
            return AiProviderService.AiTier.CHEAP;
        }
    }

    private String getTranscriptForRange(List<WhisperService.TranscriptSegment> transcript,
                                          int startSec, int endSec) {
        if (transcript == null || transcript.isEmpty()) return "";
        return transcript.stream()
                .filter(seg -> seg.endTime() >= startSec && seg.startTime() <= endSec)
                .map(WhisperService.TranscriptSegment::text)
                .collect(Collectors.joining(" "));
    }

    public List<ClipSuggestion> getSuggestionsForVideo(String videoUrl) {
        return clipSuggestionRepository.findBySourceVideoUrlOrderByConfidenceScoreDesc(videoUrl);
    }
}
