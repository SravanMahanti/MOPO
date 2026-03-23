package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Film Health Score — A composite 0-100 score representing the overall health of a film.
 * Combines: piracy risk, audience buzz, box office trajectory, and marketing effectiveness.
 * This is MOPO's unique per-film dashboard metric.
 */
@Service
public class FilmHealthScoreService {

    private static final Logger log = LoggerFactory.getLogger(FilmHealthScoreService.class);

    private final MovieRepository movieRepository;
    private final MovieReviewRepository movieReviewRepository;
    private final PiracyReportRepository piracyReportRepository;

    public FilmHealthScoreService(
            MovieRepository movieRepository,
            MovieReviewRepository movieReviewRepository,
            PiracyReportRepository piracyReportRepository) {
        this.movieRepository = movieRepository;
        this.movieReviewRepository = movieReviewRepository;
        this.piracyReportRepository = piracyReportRepository;
    }

    public Map<String, Object> calculateHealthScore(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return Map.of("error", "Movie not found");
        }

        Movie movie = movieOpt.get();
        Map<String, Object> result = new LinkedHashMap<>();

        // 1. Audience Buzz Score (0-25 points)
        double audienceBuzz = calculateAudienceBuzz(movie);

        // 2. Piracy Risk Score (0-25 points, inverted — lower piracy = higher score)
        double piracyHealth = calculatePiracyHealth(movie);

        // 3. Box Office Trajectory (0-25 points)
        double boxOfficeTrajectory = calculateBoxOfficeTrajectory(movie);

        // 4. Content Strength (0-25 points)
        double contentStrength = calculateContentStrength(movie);

        // Composite score
        double totalScore = audienceBuzz + piracyHealth + boxOfficeTrajectory + contentStrength;
        int healthScore = (int) Math.round(Math.min(100, Math.max(0, totalScore)));

        // Health grade
        String grade;
        String status;
        if (healthScore >= 85) { grade = "A+"; status = "Excellent"; }
        else if (healthScore >= 75) { grade = "A"; status = "Strong"; }
        else if (healthScore >= 65) { grade = "B+"; status = "Good"; }
        else if (healthScore >= 55) { grade = "B"; status = "Average"; }
        else if (healthScore >= 40) { grade = "C"; status = "Needs Attention"; }
        else { grade = "D"; status = "Critical"; }

        result.put("movieId", movieId);
        result.put("movieTitle", movie.getTitle());
        result.put("posterUrl", movie.getPosterUrl());
        result.put("healthScore", healthScore);
        result.put("grade", grade);
        result.put("status", status);

        // Breakdown
        Map<String, Object> breakdown = new LinkedHashMap<>();
        breakdown.put("audienceBuzz", Map.of(
            "score", Math.round(audienceBuzz),
            "maxScore", 25,
            "label", "Audience Buzz",
            "description", "Fan engagement, watchlists, favorites & reviews"
        ));
        breakdown.put("piracyHealth", Map.of(
            "score", Math.round(piracyHealth),
            "maxScore", 25,
            "label", "Piracy Protection",
            "description", "Content security and takedown effectiveness"
        ));
        breakdown.put("boxOfficeTrajectory", Map.of(
            "score", Math.round(boxOfficeTrajectory),
            "maxScore", 25,
            "label", "Revenue Health",
            "description", "Box office performance and revenue trajectory"
        ));
        breakdown.put("contentStrength", Map.of(
            "score", Math.round(contentStrength),
            "maxScore", 25,
            "label", "Content Strength",
            "description", "TMDB rating, popularity & completeness"
        ));
        result.put("breakdown", breakdown);

        // Recommendations
        List<String> recommendations = new ArrayList<>();
        if (audienceBuzz < 15) recommendations.add("Run a fan engagement campaign to boost audience awareness");
        if (piracyHealth < 15) recommendations.add("Enable piracy monitoring — unauthorized copies may be circulating");
        if (boxOfficeTrajectory < 15) recommendations.add("Consider adjusting release strategy or marketing spend");
        if (contentStrength < 15) recommendations.add("Update film metadata and ensure promotional materials are complete");
        if (recommendations.isEmpty()) recommendations.add("Film health is strong — maintain current strategy");
        result.put("recommendations", recommendations);

        result.put("calculatedAt", LocalDate.now().toString());

        return result;
    }

    private double calculateAudienceBuzz(Movie movie) {
        double score = 0;

        // Review count contributes up to 15 points
        try {
            long reviewCount = movieReviewRepository.countByMovieId(movie.getId());
            score += Math.min(15, reviewCount * 2);
        } catch (Exception e) {
            log.debug("Could not fetch review count: {}", e.getMessage());
        }

        // TMDB vote count as a proxy for audience engagement (up to 10 points)
        if (movie.getTmdbVoteCount() != null) {
            if (movie.getTmdbVoteCount() > 5000) score += 10;
            else if (movie.getTmdbVoteCount() > 1000) score += 7;
            else if (movie.getTmdbVoteCount() > 100) score += 4;
            else score += 2;
        }

        return Math.min(25, score);
    }

    private double calculatePiracyHealth(Movie movie) {
        // Start at full health (25), subtract for piracy issues
        double score = 25;

        try {
            List<PiracyReport> reports = piracyReportRepository.findByMovie(movie);
            if (!reports.isEmpty()) {
                // More active piracy reports = lower health
                long activeThreats = reports.stream()
                    .filter(PiracyReport::getIsActive)
                    .count();
                score -= Math.min(15, activeThreats * 3);

                // Having monitoring is good — at least they're watching
                score += 2;
            }
        } catch (Exception e) {
            log.debug("Could not fetch piracy data: {}", e.getMessage());
            score = 18;
        }

        return Math.max(0, Math.min(25, score));
    }

    private double calculateBoxOfficeTrajectory(Movie movie) {
        double score = 0;

        // Revenue vs Budget ratio
        BigDecimal revenue = movie.getRevenue();
        BigDecimal budget = movie.getBudget();

        if (revenue != null && budget != null && budget.compareTo(BigDecimal.ZERO) > 0) {
            double ratio = revenue.doubleValue() / budget.doubleValue();
            if (ratio >= 3.0) score += 15;
            else if (ratio >= 2.0) score += 12;
            else if (ratio >= 1.0) score += 8;
            else if (ratio >= 0.5) score += 4;
            else score += 1;
        } else if (revenue != null && revenue.compareTo(BigDecimal.ZERO) > 0) {
            // Has revenue but no budget data
            score += 10;
        } else {
            // Pre-release or no data — neutral
            score += 8;
        }

        // Recency bonus (newer films get trajectory boost)
        if (movie.getReleaseDate() != null) {
            long daysSinceRelease = ChronoUnit.DAYS.between(movie.getReleaseDate(), LocalDate.now());
            if (daysSinceRelease < 0) {
                score += 10; // Unreleased — full anticipation bonus
            } else if (daysSinceRelease <= 30) {
                score += 8; // In theater window
            } else if (daysSinceRelease <= 90) {
                score += 5; // Post-theater
            } else {
                score += 2; // Catalog title
            }
        } else {
            score += 5;
        }

        return Math.min(25, score);
    }

    private double calculateContentStrength(Movie movie) {
        double score = 0;

        // TMDB Rating (up to 10 points)
        if (movie.getTmdbRating() != null) {
            score += Math.min(10, movie.getTmdbRating());
        } else {
            score += 3; // No rating — partial credit
        }

        // Popularity (up to 8 points)
        if (movie.getPopularity() != null) {
            if (movie.getPopularity() > 100) score += 8;
            else if (movie.getPopularity() > 50) score += 6;
            else if (movie.getPopularity() > 20) score += 4;
            else score += 2;
        }

        // Completeness (up to 7 points) — how much metadata is filled
        int fields = 0;
        if (movie.getDescription() != null && !movie.getDescription().isEmpty()) fields++;
        if (movie.getPosterUrl() != null && !movie.getPosterUrl().isEmpty()) fields++;
        if (movie.getTrailerUrl() != null && !movie.getTrailerUrl().isEmpty()) fields++;
        if (movie.getGenre() != null && !movie.getGenre().isEmpty()) fields++;
        if (movie.getDirector() != null && !movie.getDirector().isEmpty()) fields++;
        if (movie.getCast() != null && !movie.getCast().isEmpty()) fields++;
        if (movie.getTagline() != null && !movie.getTagline().isEmpty()) fields++;
        score += fields; // 1 point per filled field, max 7

        return Math.min(25, score);
    }
}
