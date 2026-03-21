package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.SceneReaction;
import com.mopo.entity.SceneReaction.Emotion;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.SceneReactionRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Scene Emotion Heatmap: tracks fan reactions at different movie timestamps
 * and provides director alignment analysis.
 */
@Service
public class SceneEmotionService {

    private static final Logger log = LoggerFactory.getLogger(SceneEmotionService.class);

    private final SceneReactionRepository sceneReactionRepository;
    private final MovieRepository movieRepository;
    private final AiProviderService aiProviderService;

    public SceneEmotionService(SceneReactionRepository sceneReactionRepository,
                               MovieRepository movieRepository,
                               AiProviderService aiProviderService) {
        this.sceneReactionRepository = sceneReactionRepository;
        this.movieRepository = movieRepository;
        this.aiProviderService = aiProviderService;
    }

    /**
     * Record a fan's emotional reaction at a specific movie timestamp.
     */
    public SceneReaction recordReaction(Long movieId, Long userId, int timestampSeconds, String emotionStr) {
        try {
            Emotion emotion = Emotion.valueOf(emotionStr.toUpperCase());

            SceneReaction reaction = new SceneReaction();
            reaction.setMovieId(movieId);
            reaction.setUserId(userId);
            reaction.setTimestampSeconds(timestampSeconds);
            reaction.setEmotion(emotion);
            reaction.setCreatedAt(LocalDateTime.now());

            return sceneReactionRepository.save(reaction);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid emotion: " + emotionStr, e);
        }
    }

    /**
     * Get an emotion heatmap for a movie.
     * Aggregates all fan reactions into a map of {timestamp → emotion distribution}.
     */
    public List<Map<String, Object>> getEmotionHeatmap(Long movieId) {
        List<SceneReaction> reactions = sceneReactionRepository.findByMovieId(movieId);

        if (reactions.isEmpty()) {
            return new ArrayList<>();
        }

        Map<Integer, Map<Emotion, Integer>> emotionCounts = new TreeMap<>();

        for (SceneReaction reaction : reactions) {
            emotionCounts.computeIfAbsent(reaction.getTimestampSeconds(), k -> new HashMap<>())
                    .merge(reaction.getEmotion(), 1, Integer::sum);
        }

        List<Map<String, Object>> heatmap = new ArrayList<>();

        for (Map.Entry<Integer, Map<Emotion, Integer>> entry : emotionCounts.entrySet()) {
            Integer timestamp = entry.getKey();
            Map<Emotion, Integer> emotions = entry.getValue();

            int total = emotions.values().stream().mapToInt(Integer::intValue).sum();

            Map<String, Object> heatmapPoint = new LinkedHashMap<>();
            heatmapPoint.put("timestamp", timestamp);
            heatmapPoint.put("totalReactions", total);

            Map<String, Double> emotionPercentages = new LinkedHashMap<>();
            for (Emotion emotion : Emotion.values()) {
                int count = emotions.getOrDefault(emotion, 0);
                double percentage = total > 0 ? (count * 100.0) / total : 0.0;
                emotionPercentages.put(emotion.toString().toLowerCase(), Math.round(percentage * 10.0) / 10.0);
            }
            heatmapPoint.put("emotions", emotionPercentages);

            heatmap.add(heatmapPoint);
        }

        return heatmap;
    }

    /**
     * Analyze director alignment: do user's reactions match director's intended emotional beats?
     * Uses MEDIUM tier AI for sophisticated analysis, with heuristic fallback.
     */
    public Map<String, Object> getDirectorAlignmentScore(Long movieId, Long userId) {
        try {
            Movie movie = movieRepository.findById(movieId).orElse(null);
            if (movie == null) {
                return Map.of("error", "Movie not found");
            }

            List<SceneReaction> userReactions = sceneReactionRepository.findByMovieIdAndUserId(movieId, userId);

            if (userReactions.isEmpty()) {
                return Map.of("alignmentScore", 0, "message", "No reactions recorded yet");
            }

            Optional<String> aiResponse = analyzeAlignmentWithAi(movie, userReactions);

            if (aiResponse.isPresent()) {
                return parseAiAlignmentAnalysis(aiResponse.get());
            }

            log.info("AI alignment analysis failed; using heuristic fallback");
            return analyzeAlignmentHeuristic(movie, userReactions);
        } catch (Exception e) {
            log.error("Error analyzing director alignment: {}", e.getMessage(), e);
            return Map.of("alignmentScore", 0, "error", e.getMessage());
        }
    }

    /**
     * Analyze alignment using AI (MEDIUM tier).
     */
    private Optional<String> analyzeAlignmentWithAi(Movie movie, List<SceneReaction> userReactions) {
        String genreContext = movie.getGenre() != null ? movie.getGenre() : "unknown";
        String emotionSummary = summarizeReactions(userReactions);

        String systemPrompt = """
                You are a film studies expert analyzing viewer engagement with directorial intent.
                Analyze if the viewer's emotional reactions align with the expected emotional beats of the film.
                Your response MUST be valid JSON:
                {
                  "alignmentScore": 0-100,
                  "analysis": "brief explanation",
                  "matchedBeats": ["beat1", "beat2"],
                  "missedBeats": ["beat3"]
                }""";

        String userMessage = String.format("""
                Film: %s
                Genre: %s
                Director: %s

                Viewer emotional reactions across the film:
                %s

                Analyze how well the viewer's reactions align with typical directorial intent for this genre.""",
                movie.getTitle(),
                genreContext,
                movie.getDirector() != null ? movie.getDirector() : "Unknown",
                emotionSummary
        );

        return aiProviderService.sendMessageMedium(systemPrompt, userMessage);
    }

    /**
     * Parse AI alignment analysis response.
     */
    private Map<String, Object> parseAiAlignmentAnalysis(String aiResponse) {
        try {
            var analysisData = new com.fasterxml.jackson.databind.ObjectMapper()
                    .readValue(aiResponse, Map.class);

            int alignmentScore = ((Number) analysisData.getOrDefault("alignmentScore", 0)).intValue();
            String analysis = (String) analysisData.getOrDefault("analysis", "");
            List<String> matchedBeats = (List<String>) analysisData.getOrDefault("matchedBeats", new ArrayList<>());
            List<String> missedBeats = (List<String>) analysisData.getOrDefault("missedBeats", new ArrayList<>());

            return Map.of(
                    "alignmentScore", alignmentScore,
                    "analysis", analysis,
                    "matchedBeats", matchedBeats,
                    "missedBeats", missedBeats,
                    "source", "ai"
            );
        } catch (Exception e) {
            log.error("Error parsing AI alignment analysis: {}", e.getMessage());
            return Map.of("error", "Failed to parse AI response");
        }
    }

    /**
     * Heuristic alignment: simple comparison of reaction patterns vs genre expectations.
     */
    private Map<String, Object> analyzeAlignmentHeuristic(Movie movie, List<SceneReaction> userReactions) {
        Map<Emotion, Integer> emotionCounts = new HashMap<>();
        for (SceneReaction reaction : userReactions) {
            emotionCounts.merge(reaction.getEmotion(), 1, Integer::sum);
        }

        String genre = movie.getGenre() != null ? movie.getGenre().toLowerCase() : "";

        int alignmentScore = calculateHeuristicAlignment(genre, emotionCounts);

        List<String> matchedBeats = new ArrayList<>();
        List<String> missedBeats = new ArrayList<>();

        if (genre.contains("action") && emotionCounts.getOrDefault(Emotion.EXCITED, 0) > 2) {
            matchedBeats.add("high_energy_sequences");
        } else if (genre.contains("action")) {
            missedBeats.add("high_energy_sequences");
        }

        if (genre.contains("drama") && emotionCounts.getOrDefault(Emotion.SAD, 0) > 1) {
            matchedBeats.add("emotional_climax");
        } else if (genre.contains("drama")) {
            missedBeats.add("emotional_climax");
        }

        if (genre.contains("comedy") && emotionCounts.getOrDefault(Emotion.HAPPY, 0) > 2) {
            matchedBeats.add("comedic_moments");
        }

        if (emotionCounts.getOrDefault(Emotion.TENSE, 0) > 1 && genre.contains("thriller")) {
            matchedBeats.add("suspenseful_scenes");
        }

        return Map.of(
                "alignmentScore", alignmentScore,
                "analysis", String.format("Heuristic analysis for %s film", genre),
                "matchedBeats", matchedBeats,
                "missedBeats", missedBeats,
                "source", "heuristic"
        );
    }

    /**
     * Calculate alignment score heuristically based on emotion distribution.
     */
    private int calculateHeuristicAlignment(String genre, Map<Emotion, Integer> emotionCounts) {
        int score = 50;

        if (genre.contains("action")) {
            int excitedCount = emotionCounts.getOrDefault(Emotion.EXCITED, 0);
            score += Math.min(excitedCount * 10, 30);
        }

        if (genre.contains("drama") || genre.contains("romance")) {
            int sadCount = emotionCounts.getOrDefault(Emotion.SAD, 0);
            score += Math.min(sadCount * 8, 20);
        }

        if (genre.contains("horror")) {
            int scaredCount = emotionCounts.getOrDefault(Emotion.SCARED, 0);
            score += Math.min(scaredCount * 10, 25);
        }

        if (genre.contains("comedy")) {
            int happyCount = emotionCounts.getOrDefault(Emotion.HAPPY, 0);
            score += Math.min(happyCount * 8, 20);
        }

        return Math.min(score, 100);
    }

    /**
     * Summarize user reactions for AI analysis.
     */
    private String summarizeReactions(List<SceneReaction> reactions) {
        Map<Emotion, Integer> emotionCounts = new HashMap<>();
        for (SceneReaction reaction : reactions) {
            emotionCounts.merge(reaction.getEmotion(), 1, Integer::sum);
        }

        return emotionCounts.entrySet().stream()
                .map(e -> String.format("%s: %d times", e.getKey().toString().toLowerCase(), e.getValue()))
                .collect(Collectors.joining(", "));
    }
}
