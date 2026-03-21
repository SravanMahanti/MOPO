package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.regex.Pattern;

/**
 * AI Spoiler Shield: analyzes text for spoiler content and generates personalized reviews.
 * Uses AI for sophisticated spoiler detection, falls back to keyword-based heuristics.
 */
@Service
public class SpoilerShieldService {

    private static final Logger log = LoggerFactory.getLogger(SpoilerShieldService.class);

    private final AiProviderService aiProviderService;
    private final MovieRepository movieRepository;
    private final FanSocialService fanSocialService;
    private final ObjectMapper objectMapper;

    private static final Pattern SPOILER_PATTERNS = Pattern.compile(
            "\\b(dies|is actually|turns out|plot twist|ending|reveals?|spoiler|death|killed|murders?|" +
                    "cheats on|leaves with|admits|confesses|discovers|realizes|twist)\\b",
            Pattern.CASE_INSENSITIVE
    );

    private static final List<String> SPOILER_KEYWORDS = Arrays.asList(
            "dies", "is actually", "turns out", "ending", "plot twist", "reveals",
            "death", "killed", "murders", "spoiler", "twist", "ending scene",
            "final scene", "last scene", "actually is", "was the", "all along"
    );

    public SpoilerShieldService(AiProviderService aiProviderService,
                                MovieRepository movieRepository,
                                FanSocialService fanSocialService,
                                ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.movieRepository = movieRepository;
        this.fanSocialService = fanSocialService;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyze text for spoiler intensity and detected spoilers.
     * Returns a score (0-100), list of detected spoilers, and safe snippet.
     */
    public Map<String, Object> analyzeSpoilerLevel(String text, Long movieId) {
        try {
            Optional<String> aiResponse = analyzeSpoilerWithAi(text, movieId);

            if (aiResponse.isPresent()) {
                return parseAiSpoilerAnalysis(aiResponse.get(), text);
            }

            log.info("AI spoiler analysis failed; using heuristic fallback");
            return analyzeSpoilerHeuristic(text);
        } catch (Exception e) {
            log.error("Error analyzing spoiler level: {}", e.getMessage(), e);
            return analyzeSpoilerHeuristic(text);
        }
    }

    /**
     * Analyze spoiler content using AI (CHEAP tier).
     */
    private Optional<String> analyzeSpoilerWithAi(String text, Long movieId) {
        Movie movie = movieRepository.findById(movieId).orElse(null);
        String movieContext = movie != null ? String.format("Movie: %s (%s)", movie.getTitle(), movie.getGenre()) : "Unknown movie";

        String systemPrompt = """
                You are a spoiler detection expert. Analyze text for spoiler intensity and specific spoilers.
                Your response MUST be valid JSON with this exact structure:
                {
                  "spoilerScore": 0-100,
                  "detectedSpoilers": ["spoiler 1", "spoiler 2"],
                  "isSpoiler": true/false,
                  "confidence": 0-100,
                  "redactionSuggestion": "highlighted portions with ***SPOILER***"
                }""";

        String userMessage = String.format("""
                %s

                Analyze this text for spoilers:
                "%s"

                Rate spoiler intensity 0-100. Extract specific spoilers. Suggest redactions.""", movieContext, text);

        return aiProviderService.sendMessageCheap(systemPrompt, userMessage);
    }

    /**
     * Parse AI spoiler analysis response.
     */
    private Map<String, Object> parseAiSpoilerAnalysis(String aiResponse, String text) {
        try {
            var analysisData = objectMapper.readValue(aiResponse, Map.class);

            int spoilerScore = ((Number) analysisData.getOrDefault("spoilerScore", 0)).intValue();
            List<String> detectedSpoilers = (List<String>) analysisData.getOrDefault("detectedSpoilers", new ArrayList<>());
            String redaction = (String) analysisData.getOrDefault("redactionSuggestion", text);

            return Map.of(
                    "score", spoilerScore,
                    "detectedSpoilers", detectedSpoilers,
                    "isSpoiler", spoilerScore > 40,
                    "safeSnippet", redaction.isEmpty() ? text : redaction
            );
        } catch (Exception e) {
            log.error("Error parsing AI spoiler analysis: {}", e.getMessage());
            return analyzeSpoilerHeuristic(text);
        }
    }

    /**
     * Heuristic spoiler detection using keyword-based scoring.
     */
    private Map<String, Object> analyzeSpoilerHeuristic(String text) {
        int spoilerScore = 0;
        List<String> detectedSpoilers = new ArrayList<>();

        String lowerText = text.toLowerCase();

        for (String keyword : SPOILER_KEYWORDS) {
            if (lowerText.contains(keyword)) {
                detectedSpoilers.add(keyword);
                spoilerScore += 15;
            }
        }

        spoilerScore = Math.min(spoilerScore, 100);

        String safeSnippet = redactSpoilers(text);

        return Map.of(
                "score", spoilerScore,
                "detectedSpoilers", detectedSpoilers,
                "isSpoiler", spoilerScore > 40,
                "safeSnippet", safeSnippet
        );
    }

    /**
     * Redact spoiler keywords in text.
     */
    private String redactSpoilers(String text) {
        String result = text;
        for (String keyword : SPOILER_KEYWORDS) {
            result = result.replaceAll("(?i)\\b" + Pattern.quote(keyword) + "\\b",
                    "***SPOILER***");
        }
        return result;
    }

    /**
     * Generate a personalized review based on user's taste profile.
     */
    public Map<String, Object> getPersonalizedReview(Long movieId, Long userId) {
        try {
            Movie movie = movieRepository.findById(movieId).orElse(null);
            if (movie == null) {
                return Map.of("error", "Movie not found");
            }

            Optional<String> aiResponse = generatePersonalizedReviewWithAi(movie, userId);

            if (aiResponse.isPresent()) {
                return Map.of(
                        "review", aiResponse.get(),
                        "source", "ai",
                        "personalizedForUser", userId
                );
            }

            log.info("AI review generation failed; using heuristic fallback");
            return generateHeuristicReview(movie, userId);
        } catch (Exception e) {
            log.error("Error generating personalized review: {}", e.getMessage(), e);
            return generateHeuristicReview(movieRepository.findById(movieId).orElse(null), userId);
        }
    }

    /**
     * Generate personalized review using AI (MEDIUM tier for better quality).
     */
    private Optional<String> generatePersonalizedReviewWithAi(Movie movie, Long userId) {
        String systemPrompt = """
                You are a film critic specializing in personalized movie recommendations.
                Write a brief (2-3 sentences) personalized review that explains why THIS user should watch THIS movie.
                Consider the user's watch history and taste in your review.""";

        String userMessage = String.format("""
                Movie: %s
                Genre: %s
                Director: %s
                Rating: %.1f/10
                Description: %s

                Write a brief personalized review for user %d.""",
                movie.getTitle(),
                movie.getGenre() != null ? movie.getGenre() : "Unknown",
                movie.getDirector() != null ? movie.getDirector() : "Unknown",
                movie.getTmdbRating() != null ? movie.getTmdbRating() : 0.0,
                movie.getDescription() != null ? movie.getDescription().substring(0, Math.min(200, movie.getDescription().length())) : "",
                userId
        );

        return aiProviderService.sendMessageMedium(systemPrompt, userMessage);
    }

    /**
     * Heuristic review: return movie description + genre match against user's favorites.
     */
    private Map<String, Object> generateHeuristicReview(Movie movie, Long userId) {
        if (movie == null) {
            return Map.of("error", "Movie not found");
        }

        String review = movie.getDescription() != null ? movie.getDescription() : "A film worth watching.";
        if (review.length() > 300) {
            review = review.substring(0, 300) + "...";
        }

        Double userGenreMatch = fanSocialService.calculateGenreMatch(userId, movie.getGenre());

        return Map.of(
                "review", review,
                "source", "heuristic",
                "genreMatchPercentage", userGenreMatch != null ? userGenreMatch : 0.0,
                "personalizedForUser", userId
        );
    }
}
