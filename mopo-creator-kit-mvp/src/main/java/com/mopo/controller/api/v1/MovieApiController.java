package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieDto;
import com.mopo.dto.api.PagedResponse;
import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.FanSocialService;
import com.mopo.service.MovieExtrasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/movies")
@Tag(name = "Movies", description = "Movie discovery, search, reviews, and comments")
public class MovieApiController {

    private final MovieRepository movieRepository;
    private final UserRepository userRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;
    private final FanSocialService fanSocialService;
    private final MovieExtrasService extrasService;

    public MovieApiController(MovieRepository movieRepository,
                              UserRepository userRepository,
                              FanFavoriteRepository fanFavoriteRepository,
                              FanWatchlistRepository fanWatchlistRepository,
                              FanSocialService fanSocialService,
                              MovieExtrasService extrasService) {
        this.movieRepository = movieRepository;
        this.userRepository = userRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
        this.fanSocialService = fanSocialService;
        this.extrasService = extrasService;
    }

    @GetMapping
    @Operation(summary = "Search and list movies with pagination and filters")
    public ResponseEntity<ApiResponse<PagedResponse<MovieDto>>> searchMovies(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String genre,
            @RequestParam(required = false) String language,
            @RequestParam(required = false) String originalLanguage,
            @RequestParam(defaultValue = "false") boolean includeContext,
            @RequestParam(defaultValue = "popular") String sort,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "12") int size,
            Authentication authentication) {

        try {
            // BR-2/BR-3 + R3-1: every sort needs a deterministic tiebreaker (id)
            // or pages overlap on ties; "newest" must put NULL releaseDates
            // LAST (Postgres DESC puts NULLs first, so the newest list was
            // full of dateless movies with no releaseDate/posterUrl).
            // NOTE (R3-1 root cause, round 4): Sort.Order.with(NULLS_LAST) does NOT
            // work on the Specification path — Spring Data JPA 3.2 silently
            // drops Sort.NullHandling for Criteria queries, and JpaOrder
            // .with(NULLS_LAST) is dropped too (both verified by
            // MovieNewestSortTest). The round-3 JPQL fix was worse: it bound
            // a NULL :q inside LOWER(CONCAT(...)) and Postgres failed with
            // "function lower(bytea) does not exist" (pgjdbc sends the null
            // parameter as bytea; the ":q IS NULL" guard cannot help because
            // Postgres type-checks lower() at parse time). "newest"
            // therefore uses the dedicated Criteria-API repository method
            // (MovieRepositoryCustomImpl), which only adds a LIKE predicate
            // for non-null filters and orders by an explicit CASE expression.
            // Two-tier catalog (V45): rails/browse (no q) are display-tier
            // only, so poster-less context_only records never land on the
            // dashboard/discover. Search (non-blank q) automatically
            // includes context_only — finding an old film by name is the
            // whole point of that tier. includeContext=true forces
            // context inclusion for browse calls (e.g. an "all Telugu
            // films ever" listing). "hidden" is excluded in every case.
            // originalLanguage is the exact ISO-code filter (e.g. "te");
            // the legacy `language` LIKE filter misses Telugu-original
            // films whose spoken-language list lacks the "Telugu" token.
            boolean includeContextOnly = includeContext || (q != null && !q.isBlank());

            Page<Movie> moviesPage;
            if ("newest".equals(sort)) {
                moviesPage = movieRepository.findNewest(
                        blankToNull(q), blankToNull(genre), blankToNull(language),
                        blankToNull(originalLanguage), includeContextOnly,
                        PageRequest.of(page, Math.min(size, 36)));
            } else {
                Specification<Movie> spec = MovieSpecifications.withFilters(
                        q, genre, language, originalLanguage, includeContextOnly);
                Sort sortOrder = switch (sort) {
                    case "rating" -> Sort.by(Sort.Direction.DESC, "tmdbRating", "id");
                    case "title" -> Sort.by(Sort.Direction.ASC, "title", "id");
                    // R5-2: "oldest" used to fall through to the popularity
                    // default, so it silently returned the popular order.
                    // ASC puts NULL releaseDates last on Postgres, so
                    // dateless films never top the oldest list.
                    case "oldest" -> Sort.by(Sort.Direction.ASC, "releaseDate", "id");
                    default -> Sort.by(Sort.Direction.DESC, "popularity", "id");
                };
                Pageable pageable = PageRequest.of(page, Math.min(size, 36), sortOrder);
                moviesPage = movieRepository.findAll(spec, pageable);
            }

            User user = getUser(authentication);
            Set<Long> favIds = Set.of();
            Set<Long> wlIds = Set.of();
            if (user != null) {
                favIds = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId())
                        .stream().map(f -> f.getMovie().getId()).collect(Collectors.toSet());
                wlIds = fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId())
                        .stream().map(w -> w.getMovie().getId()).collect(Collectors.toSet());
            }

            Set<Long> finalFavIds = favIds;
            Set<Long> finalWlIds = wlIds;

            Page<MovieDto> dtoPage = moviesPage.map(movie -> {
                MovieDto dto = MovieDto.from(movie);
                dto.setIsFavorited(finalFavIds.contains(movie.getId()));
                dto.setIsInWatchlist(finalWlIds.contains(movie.getId()));
                return dto;
            });

            return ResponseEntity.ok(ApiResponse.ok(PagedResponse.from(dtoPage)));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to search movies: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get movie details with reviews, comments, and ratings")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getMovie(
            @PathVariable Long id, Authentication authentication) {
        try {
            Movie movie = movieRepository.findById(id).orElse(null);
            // Hidden tier is excluded everywhere, including direct detail
            // access; context_only detail pages ARE served (search lands
            // here). Same 404 as a missing id — no existence leak.
            if (movie == null || Movie.TIER_HIDDEN.equals(movie.getVisibilityTier())) {
                return ResponseEntity.status(404)
                        .body(ApiResponse.error("Movie not found"));
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("movie", MovieDto.from(movie));

            List<MovieReview> reviews = fanSocialService.getMovieReviews(id);
            List<Map<String, Object>> reviewList = reviews.stream().map(r -> {
                Map<String, Object> rm = new LinkedHashMap<>();
                rm.put("id", r.getId());
                rm.put("userId", r.getUser().getId());
                rm.put("userName", r.getUser().getName());
                rm.put("rating", r.getRating());
                rm.put("reviewText", r.getReviewText());
                rm.put("spoiler", r.isSpoiler());
                rm.put("helpfulCount", extrasService.getHelpfulCount(r.getId()));
                rm.put("createdAt", r.getCreatedAt() != null ? r.getCreatedAt().toString() : null);
                return rm;
            }).toList();
            data.put("reviews", reviewList);
            data.put("reviewCount", reviews.size());
            data.put("ratingCount", reviews.size());
            data.put("averageRating", fanSocialService.getAverageRating(id));

            List<FanComment> comments = fanSocialService.getMovieComments(id);
            List<Map<String, Object>> commentList = comments.stream().map(c -> {
                Map<String, Object> cm = new LinkedHashMap<>();
                cm.put("id", c.getId());
                cm.put("userId", c.getUser().getId());
                cm.put("userName", c.getUser().getName());
                cm.put("commentText", c.getCommentText());
                cm.put("spoiler", c.isSpoiler());
                cm.put("createdAt", c.getCreatedAt() != null ? c.getCreatedAt().toString() : null);
                return cm;
            }).toList();
            data.put("comments", commentList);

            User user = getUser(authentication);
            if (user != null) {
                data.put("isFavorited", fanFavoriteRepository.existsByUserIdAndMovieId(user.getId(), id));
                data.put("isInWatchlist", fanWatchlistRepository.existsByUserIdAndMovieId(user.getId(), id));
                data.put("userReview", fanSocialService.getUserReviewForMovie(user.getId(), id)
                        .map(r -> Map.of(
                                "id", (Object) r.getId(),
                                "rating", r.getRating(),
                                "reviewText", r.getReviewText() != null ? r.getReviewText() : ""))
                        .orElse(null));
            }

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get movie: " + e.getMessage()));
        }
    }

    @GetMapping("/search")
    @Operation(summary = "Search movies by title and get paginated results")
    public ResponseEntity<ApiResponse<PagedResponse<MovieDto>>> search(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "10") int size) {
        return searchMovies(q, null, null, null, false, "popular", page, size, null);
    }

    @GetMapping("/autocomplete")
    @Operation(summary = "Search autocomplete for movies")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> autocomplete(
            @RequestParam String q) {
        try {
            if (q == null || q.length() < 2) {
                return ResponseEntity.ok(ApiResponse.ok(List.of()));
            }

            List<Movie> matches = movieRepository.findByTitleContainingIgnoreCase(q);
            List<Map<String, Object>> results = matches.stream()
                    .filter(m -> !Movie.TIER_HIDDEN.equals(m.getVisibilityTier()))
                    .limit(8)
                    .map(m -> {
                        Map<String, Object> map = new LinkedHashMap<>();
                        map.put("id", m.getId());
                        map.put("title", m.getTitle());
                        map.put("genre", m.getGenre() != null ? m.getGenre() : "");
                        map.put("posterUrl", m.getPosterUrl() != null ? m.getPosterUrl() : "");
                        map.put("year", m.getReleaseDate() != null ? String.valueOf(m.getReleaseDate().getYear()) : "");
                        return map;
                    })
                    .toList();

            return ResponseEntity.ok(ApiResponse.ok(results));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Autocomplete failed: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/review")
    @Operation(summary = "Submit or update a movie review")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitReview(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            Integer rating = (Integer) request.get("rating");
            String reviewText = (String) request.get("reviewText");
            Boolean spoiler = request.get("spoiler") != null
                    ? Boolean.parseBoolean(request.get("spoiler").toString()) : null;

            if (rating == null || rating < 1 || rating > 10) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Rating must be between 1 and 10"));
            }

            MovieReview review = fanSocialService.submitReview(user, id, rating, reviewText, spoiler);
            Double avgRating = fanSocialService.getAverageRating(id);
            long count = fanSocialService.getReviewCount(id);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reviewId", review.getId());
            data.put("averageRating", avgRating != null ? avgRating : 0);
            data.put("reviewCount", count);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to submit review: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/comment")
    @Operation(summary = "Add a comment to a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addComment(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }

            String commentText = request.get("commentText") != null
                    ? request.get("commentText").toString() : null;
            if (commentText == null || commentText.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Comment text is required"));
            }
            Boolean spoiler = null;
            if (request.get("spoiler") != null) {
                spoiler = Boolean.parseBoolean(request.get("spoiler").toString());
            }

            FanComment comment = fanSocialService.addMovieComment(user, id, commentText.trim(), spoiler);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("commentId", comment.getId());
            data.put("userName", user.getName());
            data.put("commentText", comment.getCommentText());
            data.put("spoiler", comment.isSpoiler());
            data.put("createdAt", comment.getCreatedAt().toString());

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to add comment: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/rating")
    @Operation(summary = "Average star rating for a movie (IMDb item 4, small core)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getRating(
            @PathVariable Long id, Authentication authentication) {
        try {
            if (movieRepository.findById(id).isEmpty()) {
                return ResponseEntity.status(404).body(ApiResponse.error("Movie not found"));
            }
            Double average = fanSocialService.getAverageRating(id);
            long voteCount = fanSocialService.getReviewCount(id);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("average", average != null ? average : 0);
            data.put("voteCount", voteCount);
            User user = getUser(authentication);
            Integer myRating = null;
            if (user != null) {
                myRating = fanSocialService.getUserReviewForMovie(user.getId(), id)
                        .map(MovieReview::getRating).orElse(null);
            }
            data.put("myRating", myRating);
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get rating: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/rating")
    @Operation(summary = "Rate a movie 1-10 (creates or updates the caller's rating)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitRating(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request,
            Authentication authentication) {
        try {
            User user = getUser(authentication);
            if (user == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Not authenticated"));
            }
            Integer stars = request != null ? (Integer) request.get("stars") : null;
            if (stars == null || stars < 1 || stars > 10) {
                return ResponseEntity.badRequest().body(ApiResponse.error("stars must be between 1 and 10"));
            }
            MovieReview review = fanSocialService.submitRating(user, id, stars);
            Double avgRating = fanSocialService.getAverageRating(id);
            long count = fanSocialService.getReviewCount(id);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("myRating", review.getRating());
            data.put("averageRating", avgRating != null ? avgRating : 0);
            data.put("average", avgRating != null ? avgRating : 0);
            data.put("voteCount", count);
            data.put("reviewCount", count);
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to submit rating: " + e.getMessage()));
        }
    }

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
