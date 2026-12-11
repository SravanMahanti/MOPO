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
                    "Results always share the source movie's language (NB-8) and are " +
                    "ranked by shared genres/director, then popularity. " +
                    "Useful for 'You might also like' or 'Similar movies' sections.")
    public ResponseEntity<ApiResponse<List<MovieDto>>> getSimilarMovies(
            @Parameter(description = "Movie ID to find similar movies for")
            @PathVariable Long movieId,
            @RequestParam(defaultValue = "10") int limit,
            Authentication authentication) {
        try {
            var movieOpt = movieRepository.findById(movieId);
            // Hidden tier is excluded everywhere, including as a similar
            // source. Candidate pools are display-tier only via the
            // MovieRepository finder queries (V45).
            if (movieOpt.isEmpty()
                    || Movie.TIER_HIDDEN.equals(movieOpt.get().getVisibilityTier())) {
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
     * Similar movies, fixed (NB-8, reported live by Sravan Dec 7, 2026).
     *
     * The old version mixed in every language: it matched the primary genre
     * with NO language constraint, then sorted the whole mixed set by raw
     * tmdbRating — so a 10.0/1-vote English drama ("God with Us") outranked
     * Telugu titles and landed in a Telugu movie's Similar section (proven
     * live Dec 7 for Bhari id 2214, which also returned Tamil, Bengali and
     * Korean titles). It also returned nearly the SAME 10 junk 10.0-rated
     * titles for every movie, because the global rating sort dominated and
     * genre/language barely mattered.
     *
     * New rules:
     *  1. Same language is a HARD filter: a candidate must share at least
     *     one language token with the source (comma-separated language
     *     field, case-insensitive). Multi-language sources (e.g.
     *     "English, Telugu") match on any token.
     *  2. Ranked by real similarity: +2 per shared genre, +3 same director.
     *  3. Ties break by popularity (a real signal), then rating — never by
     *     raw rating first, which lets 1-vote 10.0 junk dominate.
     *  4. Same-language backfill: candidates with no shared genre still
     *     qualify (score 0), so a genre-less source still gets same-language
     *     titles by popularity instead of an empty or foreign list.
     *  A source with no language recorded degrades to genre-only matching.
     *
     *  Two-tier catalog (V45): candidate pools are display-tier only —
     *  enforced in the MovieRepository finder queries, so context_only /
     *  hidden films are never recommended. NOTE (known flaw, deliberately
     *  not fixed here): language matching still uses the display
     *  `language` string, not originalLanguage, so a Telugu-original film
     *  whose spoken-language list lacks "Telugu" won't match Telugu
     *  sources. Changing that semantics is a separate decision.
     */
    private List<Movie> findSimilarMoviesInline(Movie source, Set<Long> excludeIds) {
        Set<String> sourceLangs = tokensLower(source.getLanguage());
        Set<String> sourceGenres = tokensLower(source.getGenre());
        String sourceDirector = source.getDirector() == null ? "" : source.getDirector().trim();

        // Candidate pool: genre matches (any language — filtered below),
        // every same-language movie (backfill + genre-less sources), and
        // same-director movies.
        Set<Movie> candidates = new java.util.LinkedHashSet<>();
        for (String genre : sourceGenres) {
            movieRepository.findByGenreContainingAndIdNot(genre, source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }
        for (String lang : sourceLangs) {
            movieRepository.findByLanguageContainingAndIdNot(lang, source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }
        if (!sourceDirector.isEmpty()) {
            movieRepository.findByDirectorAndIdNot(source.getDirector(), source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }

        List<ScoredMovie> scored = new java.util.ArrayList<>();
        for (Movie m : candidates) {
            // Hard language filter: never return a foreign-language title,
            // whatever its rating. Skipped only when the source itself has
            // no language recorded.
            if (!sourceLangs.isEmpty()
                    && java.util.Collections.disjoint(tokensLower(m.getLanguage()), sourceLangs)) {
                continue;
            }
            int score = 0;
            for (String g : tokensLower(m.getGenre())) {
                if (sourceGenres.contains(g)) score += 2;
            }
            if (!sourceDirector.isEmpty() && sourceDirector.equalsIgnoreCase(
                    m.getDirector() == null ? "" : m.getDirector().trim())) {
                score += 3;
            }
            scored.add(new ScoredMovie(m, score));
        }

        scored.sort((a, b) -> {
            int cmp = Integer.compare(b.score(), a.score());
            if (cmp != 0) return cmp;
            cmp = Double.compare(popularityOf(b.movie()), popularityOf(a.movie()));
            if (cmp != 0) return cmp;
            cmp = Double.compare(ratingOf(b.movie()), ratingOf(a.movie()));
            if (cmp != 0) return cmp;
            return Long.compare(a.movie().getId(), b.movie().getId());
        });

        return scored.stream()
                .limit(20)
                .map(ScoredMovie::movie)
                .collect(Collectors.toList());
    }

    /** One scored candidate for the similarity ranking above. */
    private record ScoredMovie(Movie movie, int score) {
    }

    /** Comma-separated field ("Action, Drama" / "English, Telugu") as a
     * lower-cased token set. The junk literal "None" (TMDB import artefact)
     * is dropped so genre-less rows never "match" each other. */
    private static Set<String> tokensLower(String csv) {
        if (csv == null) return Set.of();
        return java.util.Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.equalsIgnoreCase("None"))
                .map(String::toLowerCase)
                .collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }

    private static double popularityOf(Movie m) {
        return m.getPopularity() != null ? m.getPopularity() : 0.0;
    }

    private static double ratingOf(Movie m) {
        return m.getTmdbRating() != null ? m.getTmdbRating() : 0.0;
    }

    private User getAuthenticatedUser(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }
}
