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
 *
 * <p>Grounding (Dec 11, 2026): prompts are built only from
 * {@link CatalogContextService} — the movie's CC0/user context record (or an
 * explicit "no verified context" instruction), minimal title/year, and the
 * user's own taste activity. TMDB description/tagline/rating/director/cast/
 * genre are never prompted (TMDB free API bans AI/ML use). The heuristic
 * fallback below is not AI: it may show the catalog description to the user
 * exactly as the movie page does, and computes genre match internally.
 */
@Service
public class SpoilerShieldService {

    private static final Logger log = LoggerFactory.getLogger(SpoilerShieldService.class);

    private final AiProviderService aiProviderService;
    private final MovieRepository movieRepository;
    private final FanSocialService fanSocialService;
    private final CatalogContextService catalogContextService;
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
                                CatalogContextService catalogContextService,
                                ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.movieRepository = movieRepository;
        this.fanSocialService = fanSocialService;
        this.catalogContextService = catalogContextService;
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
     * Analyze spoiler content using AI (CHEAP tier), grounded in the movie's
     * stored CC0/user context record. When no context record exists, related
     * catalog context (display + context_only tiers) is supplied as clearly
     * labelled supplementary material and the model is told to say "unknown"
     * rather than invent plot or cast details.
     */
    private Optional<String> analyzeSpoilerWithAi(String text, Long movieId) {
        Movie movie = movieId != null ? movieRepository.findById(movieId).orElse(null) : null;
        String identity = movie != null ? catalogContextService.identify(movie) : "Unknown movie";
        String context = movie != null ? catalogContextService.contextForMovie(movie) : "";

        StringBuilder grounding = new StringBuilder();
        grounding.append("Movie: ").append(identity).append('\n');
        if (!context.isBlank()) {
            grounding.append("Verified catalog context (the ONLY facts you may use about this film):\n")
                    .append(context).append('\n');
        } else {
            grounding.append("Verified catalog context: NONE available for this film.\n");
            List<CatalogContextService.Candidate> related =
                    catalogContextService.retrieveSimilar(identity, false, 3);
            if (!related.isEmpty()) {
                grounding.append("Related catalog entries (may NOT describe this film; "
                        + "use only to recognise names/terms, never attribute their plot to this film):\n");
                for (CatalogContextService.Candidate c : related) {
                    grounding.append("- ").append(c.label());
                    if (!c.contextSnippet().isBlank()) {
                        grounding.append(": ").append(c.contextSnippet());
                    }
                    grounding.append('\n');
                }
            }
        }

        String systemPrompt = """
                You are a spoiler detection expert. Analyze text for spoiler intensity and specific spoilers.
                Grounding rules (strict):
                - Use ONLY the verified catalog context provided about the film. Do not invent plot, cast, or ending details beyond it.
                - If the provided context is insufficient to judge whether a claim is a spoiler, treat the claim's spoiler status as unknown: score based on the text's own spoiler signals (twist/death/ending language) and do not assert film facts.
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

                Rate spoiler intensity 0-100. Extract specific spoilers. Suggest redactions.""",
                grounding.toString().trim(), text);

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
     * Generate personalized review using AI (MEDIUM tier), grounded in the
     * user's actual taste (favorites/watchlist/ratings/reviews) and the
     * movie's CC0/user context record. No TMDB description, rating, director,
     * cast, or genre is prompted; with no context record the model is told
     * not to invent plot details and to ground the pitch in taste overlap.
     */
    private Optional<String> generatePersonalizedReviewWithAi(Movie movie, Long userId) {
        String identity = catalogContextService.identify(movie);
        String context = catalogContextService.contextForMovie(movie);
        String taste = catalogContextService.tasteProfile(userId);

        String systemPrompt = """
                You are a film critic specializing in personalized movie recommendations.
                Write a brief (2-3 sentences) personalized review that explains why THIS user should watch THIS movie.
                Grounding rules (strict):
                - Base the review on the user's taste profile and the verified catalog context provided.
                - Do not invent plot, cast, director, or reception details that are not in the provided context.
                - If no verified context is provided, say what kind of viewer it suits based on taste overlap only, without describing the plot.
                - Reference at least one specific film or rating from the user's taste profile when one is provided.""";

        StringBuilder userMessage = new StringBuilder();
        userMessage.append("Movie: ").append(identity).append('\n');
        if (!context.isBlank()) {
            userMessage.append("Verified catalog context:\n").append(context).append('\n');
        } else {
            userMessage.append("Verified catalog context: NONE available — do not invent plot details.\n");
        }
        if (!taste.isBlank()) {
            userMessage.append("\nThis user's taste profile (from their own activity):\n")
                    .append(taste).append('\n');
        } else {
            userMessage.append("\nThis user has no favorites, ratings, or watchlist yet; "
                    + "write a general (not personalized) recommendation and do not pretend otherwise.\n");
        }
        userMessage.append("\nWrite a brief personalized review for this user.");

        return aiProviderService.sendMessageMedium(systemPrompt, userMessage.toString());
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
