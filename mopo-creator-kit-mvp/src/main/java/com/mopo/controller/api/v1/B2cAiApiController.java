package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.MoodJourney;
import com.mopo.entity.SceneReaction;
import com.mopo.service.MoodJourneyService;
import com.mopo.service.SceneEmotionService;
import com.mopo.service.SpoilerShieldService;
import com.mopo.repository.UserRepository;
import com.mopo.entity.User;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

/**
 * B2C AI-powered feature endpoints for mood journeys, spoiler analysis, and scene emotions.
 */
@RestController
@RequestMapping("/api/v1/b2c/ai")
@Tag(name = "B2C AI Features", description = "AI-powered mood journeys, spoiler detection, and emotion heatmaps")
public class B2cAiApiController {

    private final MoodJourneyService moodJourneyService;
    private final SpoilerShieldService spoilerShieldService;
    private final SceneEmotionService sceneEmotionService;
    private final UserRepository userRepository;

    public B2cAiApiController(MoodJourneyService moodJourneyService,
                              SpoilerShieldService spoilerShieldService,
                              SceneEmotionService sceneEmotionService,
                              UserRepository userRepository) {
        this.moodJourneyService = moodJourneyService;
        this.spoilerShieldService = spoilerShieldService;
        this.sceneEmotionService = sceneEmotionService;
        this.userRepository = userRepository;
    }

    // ──── Mood Journey Endpoints ────

    @PostMapping("/mood-journey")
    @Operation(summary = "Generate an AI mood journey based on user's mood")
    public ResponseEntity<ApiResponse<Map<String, Object>>> generateMoodJourney(
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            String mood = request.get("mood");
            if (mood == null || mood.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Mood is required"));
            }

            // Mood text may be a spoken-story transcript (Telugu/English mix).
            // It is processed transiently; only the structured intent summary
            // is persisted (see MoodJourneyService privacy note).
            MoodJourneyService.JourneyResult result =
                    moodJourneyService.generateJourneyWithIntent(mood.trim(), user.getId());
            MoodJourney journey = result.journey();

            if (journey == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Failed to generate mood journey"));
            }

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("journeyId", journey.getId());
            response.put("mood", journey.getMoodDescription());
            response.put("acknowledgement", result.intent().acknowledgement());
            Map<String, Object> intentMap = new LinkedHashMap<>();
            intentMap.put("currentMood", result.intent().currentMood());
            intentMap.put("desiredFeeling", result.intent().desiredFeeling());
            intentMap.put("avoidThemes", result.intent().avoidThemes());
            intentMap.put("languagePreference", result.intent().languagePreference());
            intentMap.put("eraPreference", result.intent().eraPreference());
            intentMap.put("maxDurationMinutes", result.intent().maxDurationMinutes());
            response.put("intent", intentMap);
            response.put("filmCount", journey.getFilmCount());
            response.put("createdAt", journey.getCreatedAt().toString());

            try {
                var films = new com.fasterxml.jackson.databind.ObjectMapper()
                        .readValue(journey.getJourneyJson(), List.class);
                response.put("films", films);
                // Alias for older/mobile clients that expect `journey`
                response.put("journey", films);
            } catch (Exception e) {
                response.put("films", new ArrayList<>());
                response.put("journey", new ArrayList<>());
            }

            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to generate mood journey: " + e.getMessage()));
        }
    }

    @GetMapping("/mood-journey/history")
    @Operation(summary = "Retrieve user's past mood journeys")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getMoodJourneyHistory(
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            List<MoodJourney> journeys = moodJourneyService.getUserJourneys(user.getId());

            List<Map<String, Object>> response = journeys.stream().map(j -> {
                Map<String, Object> map = new LinkedHashMap<>();
                map.put("journeyId", j.getId());
                map.put("mood", j.getMoodDescription());
                map.put("filmCount", j.getFilmCount());
                map.put("createdAt", j.getCreatedAt().toString());
                return map;
            }).toList();

            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to retrieve mood journey history: " + e.getMessage()));
        }
    }

    // ──── Spoiler Shield Endpoints ────

    @PostMapping("/spoiler-check")
    @Operation(summary = "Analyze text for spoiler content")
    public ResponseEntity<ApiResponse<Map<String, Object>>> analyzeSpoilerContent(
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            String text = (String) request.get("text");
            Long movieId = parseLong(request.get("movieId"));

            if (text == null || text.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Text is required"));
            }

            Map<String, Object> analysis = spoilerShieldService.analyzeSpoilerLevel(text.trim(), movieId != null ? movieId : 0L);

            return ResponseEntity.ok(ApiResponse.ok(analysis));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to analyze spoiler content: " + e.getMessage()));
        }
    }

    @GetMapping("/personalized-review/{movieId}")
    @Operation(summary = "Get a personalized review based on user's taste")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPersonalizedReview(
            @PathVariable Long movieId,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            Map<String, Object> review = spoilerShieldService.getPersonalizedReview(movieId, user.getId());

            return ResponseEntity.ok(ApiResponse.ok(review));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to generate personalized review: " + e.getMessage()));
        }
    }

    // ──── Scene Emotion Endpoints ────

    @PostMapping("/scene-reaction")
    @Operation(summary = "Record a viewer's emotional reaction at a movie timestamp")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recordSceneReaction(
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            Long movieId = parseLong(request.get("movieId"));
            Integer timestampSeconds = parseInteger(request.get("timestampSeconds"));
            String emotion = (String) request.get("emotion");

            if (movieId == null || timestampSeconds == null || emotion == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("movieId, timestampSeconds, and emotion are required"));
            }

            SceneReaction reaction = sceneEmotionService.recordReaction(movieId, user.getId(), timestampSeconds, emotion);

            Map<String, Object> response = new LinkedHashMap<>();
            response.put("reactionId", reaction.getId());
            response.put("movieId", reaction.getMovieId());
            response.put("timestamp", reaction.getTimestampSeconds());
            response.put("emotion", reaction.getEmotion().toString().toLowerCase());
            response.put("recordedAt", reaction.getCreatedAt().toString());

            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Invalid emotion: " + e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to record scene reaction: " + e.getMessage()));
        }
    }

    @GetMapping("/scene-heatmap/{movieId}")
    @Operation(summary = "Get emotion heatmap for a movie")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getEmotionHeatmap(
            @PathVariable Long movieId) {
        try {
            List<Map<String, Object>> heatmap = sceneEmotionService.getEmotionHeatmap(movieId);

            return ResponseEntity.ok(ApiResponse.ok(heatmap));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get emotion heatmap: " + e.getMessage()));
        }
    }

    @GetMapping("/director-alignment/{movieId}")
    @Operation(summary = "Analyze director alignment score for user's reactions")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDirectorAlignmentScore(
            @PathVariable Long movieId,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            Map<String, Object> alignment = sceneEmotionService.getDirectorAlignmentScore(movieId, user.getId());

            return ResponseEntity.ok(ApiResponse.ok(alignment));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to analyze director alignment: " + e.getMessage()));
        }
    }

    // ──── Helper Methods ────

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    /** Accepts JSON number or numeric string (common from mobile clients). */
    private static Long parseLong(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number n) {
            return n.longValue();
        }
        if (raw instanceof String s && !s.isBlank()) {
            try {
                return Long.parseLong(s.trim());
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }

    private static Integer parseInteger(Object raw) {
        if (raw == null) {
            return null;
        }
        if (raw instanceof Number n) {
            return n.intValue();
        }
        if (raw instanceof String s && !s.isBlank()) {
            try {
                return (int) Math.round(Double.parseDouble(s.trim()));
            } catch (NumberFormatException ignored) {
                return null;
            }
        }
        return null;
    }
}
