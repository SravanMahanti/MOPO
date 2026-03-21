package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.dto.BoxOfficePredictionDto;
import com.mopo.entity.BoxOfficePrediction;
import com.mopo.entity.Movie;
import com.mopo.repository.BoxOfficePredictionRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

@Service
public class BoxOfficePredictionService {

    private static final Logger log = LoggerFactory.getLogger(BoxOfficePredictionService.class);

    private static final String SYSTEM_PROMPT = """
            You are MOPO's AI Box Office Prediction Analyst. You predict box office performance \
            for films using AI analysis of genre, cast, director, budget, release date, language, \
            and market dynamics.

            Your predictions should:
            - Estimate opening weekend, domestic total, and worldwide total in USD
            - Provide a confidence score (0-100)
            - List comparable films
            - Identify key risk factors and strengths
            - Break down market-by-market projections

            Return valid JSON with fields: predicted_opening_weekend, predicted_domestic_total, \
            predicted_worldwide_total, confidence_score, comparable_films (array), key_risk_factors \
            (array), key_strengths (array), market_breakdown (object with country keys and USD values).
            """;

    @Autowired
    private AiProviderService aiProviderService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private BoxOfficePredictionRepository predictionRepository;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Predict box office performance for a movie.
     */
    public BoxOfficePredictionDto predictBoxOffice(Long movieId, List<String> targetMarkets, Long marketingBudget) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found: " + movieId));

        String prompt = buildPredictionPrompt(movie, targetMarkets, marketingBudget);

        Optional<String> aiResponse = aiProviderService.sendMessageMedium(SYSTEM_PROMPT, prompt);

        BoxOfficePredictionDto prediction;

        if (aiResponse.isPresent()) {
            prediction = parseAiPrediction(aiResponse.get());
        } else {
            log.debug("AI prediction unavailable, using heuristic fallback");
            prediction = generateHeuristicPrediction(movie, targetMarkets, marketingBudget);
        }

        // Save prediction to database
        try {
            String predictionJson = objectMapper.writeValueAsString(prediction);
            BoxOfficePrediction saved = new BoxOfficePrediction(movieId, predictionJson, 0L, marketingBudget,
                    String.join(",", targetMarkets != null ? targetMarkets : List.of()));
            predictionRepository.save(saved);
        } catch (Exception e) {
            log.warn("Failed to save prediction to database: {}", e.getMessage());
        }

        return prediction;
    }

    /**
     * Get prediction history for a movie.
     */
    public List<BoxOfficePredictionDto> getPredictionHistory(Long movieId) {
        List<BoxOfficePrediction> history = predictionRepository.findByMovieIdOrderByPredictedAtDesc(movieId);
        List<BoxOfficePredictionDto> dtos = new ArrayList<>();

        for (BoxOfficePrediction prediction : history) {
            try {
                BoxOfficePredictionDto dto = objectMapper.readValue(prediction.getPredictionJson(),
                        BoxOfficePredictionDto.class);
                dtos.add(dto);
            } catch (Exception e) {
                log.warn("Failed to parse prediction: {}", e.getMessage());
            }
        }

        return dtos;
    }

    /**
     * Build the prompt for AI prediction.
     */
    private String buildPredictionPrompt(Movie movie, List<String> targetMarkets, Long marketingBudget) {
        StringBuilder sb = new StringBuilder();
        sb.append("Predict box office performance for this film:\n\n");

        sb.append("## Movie Details\n");
        sb.append("- Title: ").append(movie.getTitle()).append("\n");
        sb.append("- Genre: ").append(movie.getGenre() != null ? movie.getGenre() : "Unknown").append("\n");
        sb.append("- Director: ").append(movie.getDirector() != null ? movie.getDirector() : "Unknown").append("\n");
        sb.append("- Cast: ").append(movie.getCast() != null ? movie.getCast() : "Unknown").append("\n");

        if (movie.getReleaseDate() != null) {
            sb.append("- Release Date: ").append(movie.getReleaseDate()).append("\n");
        }

        if (movie.getRuntimeMinutes() != null) {
            sb.append("- Runtime: ").append(movie.getRuntimeMinutes()).append(" minutes\n");
        }

        if (movie.getBudget() != null) {
            sb.append("- Production Budget: $").append(movie.getBudget()).append("\n");
        }

        sb.append("- Language: ").append(movie.getLanguage() != null ? movie.getLanguage() : "English").append("\n");
        sb.append("- Certification: ").append(movie.getCertification() != null ? movie.getCertification() : "N/A").append("\n");

        sb.append("\n## Market Parameters\n");
        sb.append("- Target Markets: ").append(targetMarkets != null ? String.join(", ", targetMarkets) : "Worldwide").append("\n");

        if (marketingBudget != null) {
            sb.append("- Marketing Budget: $").append(marketingBudget).append("\n");
        }

        sb.append("\nProvide a detailed box office prediction in JSON format.");

        return sb.toString();
    }

    /**
     * Parse AI response into BoxOfficePredictionDto.
     */
    private BoxOfficePredictionDto parseAiPrediction(String aiResponse) {
        try {
            return objectMapper.readValue(aiResponse, BoxOfficePredictionDto.class);
        } catch (Exception e) {
            log.warn("Failed to parse AI prediction: {}", e.getMessage());
            return new BoxOfficePredictionDto();
        }
    }

    /**
     * Generate heuristic prediction based on budget and genre multipliers.
     */
    private BoxOfficePredictionDto generateHeuristicPrediction(Movie movie, List<String> targetMarkets, Long marketingBudget) {
        BoxOfficePredictionDto prediction = new BoxOfficePredictionDto();

        BigDecimal budget = movie.getBudget() != null ? movie.getBudget() : BigDecimal.valueOf(10_000_000);
        long budgetLong = budget.longValue();

        // Heuristic multipliers based on budget tier
        double multiplier = getHeuristicMultiplier(budgetLong);

        // Adjust for genre
        multiplier = adjustMultiplierByGenre(multiplier, movie.getGenre());

        // Calculate predictions
        long openingWeekend = (long) (budgetLong * 0.3 * multiplier);
        long domesticTotal = (long) (budgetLong * multiplier);
        long worldwideTotal = (long) (domesticTotal * 2.5);

        prediction.setPredictedOpeningWeekend(openingWeekend);
        prediction.setPredictedDomesticTotal(domesticTotal);
        prediction.setPredictedWorldwideTotal(worldwideTotal);
        prediction.setConfidenceScore(55); // Lower confidence for heuristic

        // Build market breakdown
        Map<String, Long> marketBreakdown = new HashMap<>();
        if (targetMarkets != null && !targetMarkets.isEmpty()) {
            long perMarketAmount = domesticTotal / targetMarkets.size();
            for (String market : targetMarkets) {
                marketBreakdown.put(market, perMarketAmount);
            }
        } else {
            marketBreakdown.put("US", domesticTotal);
            marketBreakdown.put("International", (long) (domesticTotal * 1.5));
        }
        prediction.setMarketBreakdown(marketBreakdown);

        // Add some heuristic risk factors
        prediction.setKeyRiskFactors(List.of(
                "Limited AI analysis (heuristic prediction)",
                "Market conditions may vary",
                "Release timing not considered"
        ));

        prediction.setKeyStrengths(List.of(
                "Budget-based baseline analysis",
                "Genre performance patterns"
        ));

        return prediction;
    }

    /**
     * Get multiplier based on budget tier.
     */
    private double getHeuristicMultiplier(long budgetLong) {
        if (budgetLong < 5_000_000) {
            // Low budget indie
            return 3.5;
        } else if (budgetLong < 50_000_000) {
            // Mid budget
            return 5.0;
        } else if (budgetLong < 150_000_000) {
            // High budget blockbuster
            return 3.0;
        } else {
            // Mega budget
            return 2.5;
        }
    }

    /**
     * Adjust multiplier based on genre performance.
     */
    private double adjustMultiplierByGenre(double multiplier, String genre) {
        if (genre == null) {
            return multiplier;
        }

        String genreLower = genre.toLowerCase();

        if (genreLower.contains("superhero") || genreLower.contains("action")) {
            return multiplier * 1.3;
        } else if (genreLower.contains("horror")) {
            return multiplier * 1.1;
        } else if (genreLower.contains("drama") || genreLower.contains("art")) {
            return multiplier * 0.7;
        } else if (genreLower.contains("comedy")) {
            return multiplier * 0.9;
        }

        return multiplier;
    }
}
