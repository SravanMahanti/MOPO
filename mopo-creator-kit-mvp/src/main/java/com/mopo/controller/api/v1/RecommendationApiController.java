package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieDto;
import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.repository.FanFavoriteRepository;
import com.mopo.repository.FanWatchlistRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.RecommendationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * REST API endpoints for personalized movie recommendations.
 * Supports content-based and collaborative filtering with optional AI ranking.
 */
@RestController
@RequestMapping("/api/v1/recommendations")
@Tag(name = "Recommendations", description = "AI-powered movie recommendations and similar movies")
public class RecommendationApiController {

    private static final Logger log = LoggerFactory.getLogger(RecommendationApiController.class);
    private static final int DEFAULT_LIMIT = 10;
    private static final int MAX_LIMIT = 50;

    private final RecommendationService recommendationService;
    private final MovieRepository movieRepository;
    private final UserRepository userRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;

    public RecommendationApiController(RecommendationService recommendationService,
                                       MovieRepository movieRepository,
                                       UserRepository userRepository,
                                       FanFavoriteRepository fanFavoriteRepository,
                                       FanWatchlistRepository fanWatchlistRepository) {
        this.recommendationService = recommendationService;
        this.movieRepository = movieRepository;
        this.userRepository = userRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
    }

    /**
     * Get personalized movie recommendations for the authenticated user.
     * Combines content-based filtering (genre, language) with optional AI ranking.
     *
     * @param limit Maximum number of recommendations to return (1-50, default 10)
     * @param authentication User authentication context
     * @return List of recommended movies
     */
    @GetMapping
    @Operation(summary = "Get personalized recommendations for authenticated user",
            description = "Returns AI-ranked movie recommendations based on user's favorites and viewing history. " +
                    "Uses content-based filtering (genre, language, director) with optional Claude AI ranking.")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getRecommendations(
            @RequestParam(defaultValue = "10") int limit,
            Authentication authentication) {
        try {
            User user = getAuthenticatedUser(authentication);
            if (user == null) {
                return ResponseEntity.ok(ApiResponse.error("UNAUTHORIZED", "User not authenticated"));
            }

            int effectiveLimit = Math.min(Math.max(1, limit), MAX_LIMIT);
            List<Movie> recommendations = recommendationService.getRecommendations(user);

            Set<Long> favIds = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId())
                    .stream().map(f -> f.getMovie().getId()).collect(Collectors.toSet());
            Set<Long> wlIds = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId())
                    .stream().map(w -> w.getMovie().getId()).collect(Collectors.toSet());

            List<MovieDto> result = recommendations.stream()
                    .limit(effectiveLimit)
                    .map(movie -> {
                        MovieDto dto = MovieDto.from(movie);
                        dto.setIsFavorited(favIds.contains(movie.getId()));
                        dto.setIsInWatchlist(wlIds.contains(movie.getId()));
                        return dto;
                    })
                    .collect(Collectors.toList());

            log.info("Generated {} recommendations for user {}", result.size(), user.getEmail());
            return ResponseEntity.ok(ApiResponse.ok(result, "Generated " + result.size() + " recommendations"));

        } catch (Exception e) {
            log.error("Error generating recommendations: {}", e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.error("RECOMMENDATION_ERROR", e.getMessage()));
        }
    }

    /**
     * Find movies similar to a given movie.
     * Uses genre, language, and director similarity for content-based matching.
     *
     * @param movieId ID of the reference movie
     * @param limit Maximum number of similar movies to return (1-50, default 10)
     * @param authentication User authentication context
     * @return List of similar movies
     */
    @GetMapping("/movies/{movieId}/similar")
    @Operation(summary = "Find movies similar to the specified movie",
            description = "Returns movies with similar genre, language, and director. " +
                    "Useful for 'You might also like' or 'Similar movies' sections.")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getSimilarMovies(
            @Parameter(description = "Movie ID to find similar movies for")
            @PathVariable Long movieId,
            @RequestParam(defaultValue = "10") int limit,
            Authentication authentication) {
        try {
            var movieOpt = movieRepository.findById(movieId);
            if (movieOpt.isEmpty()) {
                return ResponseEntity.ok(ApiResponse.error("NOT_FOUND", "Movie not found"));
            }

            Movie sourceMovie = movieOpt.get();
            int effectiveLimit = Math.min(Math.max(1, limit), MAX_LIMIT);

            // Use the private method from RecommendationService via reflection or create inline logic
            // For now, we'll use a simpler direct approach
            Set<Long> excludeIds = Set.of(movieId);
            List<Movie> similarMovies = findSimilarMoviesInline(sourceMovie, excludeIds);

            User user = getAuthenticatedUser(authentication);
            final Set<Long> favIds;
            final Set<Long> wlIds;
            if (user != null) {
                favIds = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId())
                        .stream().map(f -> f.getMovie().getId()).collect(Collectors.toSet());
                wlIds = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId())
                        .stream().map(w -> w.getMovie().getId()).collect(Collectors.toSet());
            } else {
                favIds = Set.of();
                wlIds = Set.of();
            }

            List<MovieDto> result = similarMovies.stream()
                    .limit(effectiveLimit)
                    .map(movie -> {
                        MovieDto dto = MovieDto.from(movie);
                        dto.setIsFavorited(favIds.contains(movie.getId()));
                        dto.setIsInWatchlist(wlIds.contains(movie.getId()));
                        return dto;
                    })
                    .collect(Collectors.toList());

            log.info("Found {} movies similar to '{}' (ID: {})", result.size(), sourceMovie.getTitle(), movieId);
            return ResponseEntity.ok(ApiResponse.ok(result, "Found " + result.size() + " similar movies"));

        } catch (Exception e) {
            log.error("Error finding similar movies for ID {}: {}", movieId, e.getMessage(), e);
            return ResponseEntity.ok(ApiResponse.error("SIMILARITY_ERROR", e.getMessage()));
        }
    }

    /**
     * Inline similarity finder: locate movies with matching genre or language.
     */
    private List<Movie> findSimilarMoviesInline(Movie source, Set<Long> excludeIds) {
        java.util.Set<Movie> similar = new java.util.LinkedHashSet<>();

        // Match by primary genre
        if (source.getGenre() != null && !source.getGenre().isEmpty()) {
            String primaryGenre = source.getGenre().split(",")[0].trim();
            if (!primaryGenre.isEmpty()) {
                movieRepository.findByGenreContainingAndIdNot(primaryGenre, source.getId())
                        .stream()
                        .filter(m -> !excludeIds.contains(m.getId()))
                        .forEach(similar::add);
            }
        }

        // Match by language
        if (source.getLanguage() != null && !source.getLanguage().isEmpty()) {
            movieRepository.findByLanguageAndIdNot(source.getLanguage(), source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(similar::add);
        }

        // Match by director (if available)
        if (source.getDirector() != null && !source.getDirector().isEmpty()) {
            movieRepository.findByDirectorAndIdNot(source.getDirector(), source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(similar::add);
        }

        return similar.stream()
                .sorted((a, b) -> {
                    // Sort by rating descending, then popularity descending
                    if (a.getTmdbRating() != null && b.getTmdbRating() != null) {
                        int ratingCmp = Double.compare(b.getTmdbRating(), a.getTmdbRating());
                        if (ratingCmp != 0) return ratingCmp;
                    }
                    return Double.compare(
                            b.getPopularity() != null ? b.getPopularity() : 0.0,
                            a.getPopularity() != null ? a.getPopularity() : 0.0
                    );
                })
                .limit(20)
                .collect(Collectors.toList());
    }

    private User getAuthenticatedUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }
}
