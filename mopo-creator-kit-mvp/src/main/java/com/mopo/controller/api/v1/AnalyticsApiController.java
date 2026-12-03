package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieDto;
import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.FanActivityRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.service.BoxOfficeService;
import com.mopo.service.MovieTalkService;
import com.mopo.service.PiracyDetectionService;
import com.mopo.service.TierGateService;
import com.mopo.service.TmdbService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/analytics")
@Tag(name = "Analytics", description = "Box office, piracy, and movie talk analytics")
public class AnalyticsApiController {

    private final BoxOfficeService boxOfficeService;
    private final PiracyDetectionService piracyDetectionService;
    private final MovieTalkService movieTalkService;
    private final TmdbService tmdbService;
    private final TierGateService tierGateService;
    private final UserRepository userRepository;
    private final PromotionRepository promotionRepository;
    private final FanActivityRepository fanActivityRepository;
    private final MovieRepository movieRepository;

    public AnalyticsApiController(BoxOfficeService boxOfficeService,
                                  PiracyDetectionService piracyDetectionService,
                                  MovieTalkService movieTalkService,
                                  TmdbService tmdbService,
                                  TierGateService tierGateService,
                                  UserRepository userRepository,
                                  PromotionRepository promotionRepository,
                                  FanActivityRepository fanActivityRepository,
                                  MovieRepository movieRepository) {
        this.boxOfficeService = boxOfficeService;
        this.piracyDetectionService = piracyDetectionService;
        this.movieTalkService = movieTalkService;
        this.tmdbService = tmdbService;
        this.tierGateService = tierGateService;
        this.userRepository = userRepository;
        this.promotionRepository = promotionRepository;
        this.fanActivityRepository = fanActivityRepository;
        this.movieRepository = movieRepository;
    }

    @GetMapping("/dashboard")
    @Operation(summary = "Get B2B dashboard stats")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getDashboardStats(Authentication authentication) {
        // PRO-only (plan flag advanced_analytics): must run before the try
        // block — the catch below would turn the gate's 402 into a 500.
        // The gate also answers 401 when there is no authenticated user,
        // replacing the manual check that used to be here.
        tierGateService.requireAdvancedAnalytics(authentication);
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();

            Map<String, Object> dashboard = new HashMap<>();

            long totalPromotions = promotionRepository.findByOwnerId(user.getId()).size();
            long totalViews = promotionRepository.sumViewCountsByOwnerId(user.getId());
            long totalEngagements = fanActivityRepository.countPromotionEngagements();
            double engagementRate = totalViews > 0
                    ? Math.round((double) totalEngagements / totalViews * 1000.0) / 10.0
                    : 0.0;

            dashboard.put("totalPromotions", totalPromotions);
            dashboard.put("totalViews", totalViews);
            dashboard.put("engagementRate", engagementRate);

            List<Movie> movies = boxOfficeService.getAllMovies();
            dashboard.put("movieCount", movies.size());

            if (!movies.isEmpty()) {
                Movie firstMovie = movies.get(0);
                dashboard.put("selectedMovieId", firstMovie.getId());
                dashboard.put("boxOfficeAnalytics", boxOfficeService.getBoxOfficeAnalytics(firstMovie.getId()));
                dashboard.put("piracyStats", piracyDetectionService.getPiracyStatistics(firstMovie.getId()));
                dashboard.put("movieTalkSummary", movieTalkService.getMovieTalkSummary(firstMovie.getId()));
            }

            return ResponseEntity.ok(ApiResponse.ok(dashboard));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to load dashboard: " + e.getMessage()));
        }
    }

    @GetMapping("/box-office/{movieId}")
    @Operation(summary = "Get box office analytics for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getBoxOfficeData(@PathVariable Long movieId) {
        try {
            Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
            if (movieOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            Map<String, Object> data = new HashMap<>();
            data.put("movie", MovieDto.from(movieOpt.get()));
            data.put("analytics", boxOfficeService.getBoxOfficeAnalytics(movieId));
            data.put("salesHistory", boxOfficeService.getSalesHistory(movieId));

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to load box office data: " + e.getMessage()));
        }
    }

    @GetMapping("/piracy/{movieId}")
    @Operation(summary = "Get piracy statistics for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getPiracyData(@PathVariable Long movieId) {
        try {
            Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
            if (movieOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            Map<String, Object> data = new HashMap<>();
            data.put("movie", MovieDto.from(movieOpt.get()));
            data.put("reports", piracyDetectionService.getReportsForMovie(movieId));
            data.put("statistics", piracyDetectionService.getPiracyStatistics(movieId));

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to load piracy data: " + e.getMessage()));
        }
    }

    @PostMapping("/piracy/{movieId}/scan")
    @Operation(summary = "Trigger a piracy scan for a movie")
    public ResponseEntity<ApiResponse<List<PiracyReport>>> scanForPiracy(
            @PathVariable Long movieId,
            @RequestParam(required = false) String additionalQuery) {
        try {
            List<PiracyReport> reports = piracyDetectionService.scanForPiracy(movieId, additionalQuery);
            return ResponseEntity.ok(ApiResponse.ok(reports,
                    "Piracy scan completed. Found " + reports.size() + " potential piracy sources."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Piracy scan failed: " + e.getMessage()));
        }
    }

    @GetMapping("/movie-talk/{movieId}")
    @Operation(summary = "Get movie talk summary and ratings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMovieTalkData(@PathVariable Long movieId) {
        try {
            Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
            if (movieOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            Map<String, Object> data = new HashMap<>();
            data.put("movie", MovieDto.from(movieOpt.get()));
            data.put("ratings", movieTalkService.getRatingsForMovie(movieId));
            data.put("summary", movieTalkService.getMovieTalkSummary(movieId));

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to load movie talk data: " + e.getMessage()));
        }
    }

    @PostMapping("/movie-talk/{movieId}/refresh")
    @Operation(summary = "Refresh movie talk ratings from external sources")
    public ResponseEntity<ApiResponse<Void>> refreshMovieTalkData(@PathVariable Long movieId) {
        try {
            movieTalkService.refreshRatings(movieId);
            return ResponseEntity.ok(ApiResponse.ok(null, "Ratings refreshed successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to refresh ratings: " + e.getMessage()));
        }
    }

    @GetMapping("/movies/search")
    @Operation(summary = "Search movies by title or return all movies if no query provided")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> searchMovies(
            @RequestParam(required = false) String query,
            @RequestParam(required = false, defaultValue = "50") Integer limit) {
        try {
            List<Movie> movies;

            if (query != null && !query.trim().isEmpty()) {
                movies = movieRepository.findByTitleContainingIgnoreCase(query.trim());
            } else {
                movies = movieRepository.findAll();
            }

            int maxResults = Math.min(movies.size(), limit != null ? limit : 50);
            List<Map<String, Object>> results = movies.stream()
                    .limit(maxResults)
                    .map(movie -> {
                        Map<String, Object> map = new HashMap<>();
                        map.put("id", movie.getId());
                        map.put("title", movie.getTitle());
                        map.put("posterUrl", movie.getPosterUrl());
                        map.put("genre", movie.getGenre());
                        map.put("releaseDate", movie.getReleaseDate());
                        map.put("tmdbRating", movie.getTmdbRating());
                        return map;
                    })
                    .toList();

            return ResponseEntity.ok(ApiResponse.ok(results));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Movie search failed: " + e.getMessage()));
        }
    }

    @PostMapping("/movies/import")
    @Operation(summary = "Import a movie from TMDB by its TMDB ID")
    public ResponseEntity<ApiResponse<MovieDto>> importMovieFromTmdb(@RequestBody ImportMovieRequest request) {
        try {
            if (request == null || request.getTmdbId() == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("tmdbId is required"));
            }
            Optional<Movie> imported = tmdbService.importMovie(request.getTmdbId());
            if (imported.isPresent()) {
                return ResponseEntity.ok(ApiResponse.ok(MovieDto.from(imported.get()),
                        "Movie imported successfully from TMDB."));
            }
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to import movie from TMDB. Check API key configuration."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Import failed: " + e.getMessage()));
        }
    }

    @PostMapping("/movies/{movieId}/refresh-tmdb")
    @Operation(summary = "Refresh a movie's metadata from TMDB")
    public ResponseEntity<ApiResponse<MovieDto>> refreshMovieFromTmdb(@PathVariable Long movieId) {
        try {
            Optional<Movie> movieOpt = movieRepository.findById(movieId);
            if (movieOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            Movie movie = movieOpt.get();
            if (movie.getTmdbId() == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("This movie has no TMDB ID. Import it from TMDB first."));
            }
            Optional<Movie> refreshed = tmdbService.refreshMovieFromTmdb(movie);
            if (refreshed.isPresent()) {
                return ResponseEntity.ok(ApiResponse.ok(MovieDto.from(refreshed.get()),
                        "Movie metadata refreshed from TMDB."));
            }
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to refresh from TMDB."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Refresh failed: " + e.getMessage()));
        }
    }

    /**
     * JSON bodies for the TMDB endpoints (Phase 2, WS3). The Next.js
     * movies page sends JSON; the old @RequestParam import returned 400
     * for every call from the page. refresh-tmdb is new: the Thymeleaf
     * analytics controller was the only caller before, and it is deleted
     * by this migration.
     */
    public static class ImportMovieRequest {
        private Integer tmdbId;

        public Integer getTmdbId() { return tmdbId; }
        public void setTmdbId(Integer tmdbId) { this.tmdbId = tmdbId; }
    }
}
