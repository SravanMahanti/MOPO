package com.mopo.controller.api.v1;

import com.mopo.dto.*;
import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieList;
import com.mopo.entity.MovieListItem;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieListService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/lists")
@Tag(name = "Movie Lists", description = "Create, manage, and browse curated movie lists")
public class MovieListApiController {

    private final MovieListService movieListService;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;

    public MovieListApiController(MovieListService movieListService, UserRepository userRepository,
                                  MovieRepository movieRepository) {
        this.movieListService = movieListService;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
    }

    @PostMapping
    @Operation(summary = "Create a new movie list")
    public ResponseEntity<ApiResponse<MovieListDto>> createList(
            @RequestBody CreateMovieListRequest request,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            MovieList list = movieListService.createList(userId, request.getTitle(),
                    request.getDescription(), request.getIsPublic());

            return ResponseEntity.ok(ApiResponse.ok(convertToDto(list, userId)));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("LIST_CREATE_ERROR", safeMessage(e))
            );
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a list with all its items")
    public ResponseEntity<ApiResponse<MovieListDto>> getList(
            @PathVariable Long id,
            Authentication authentication) {

        try {
            MovieList list = movieListService.getListWithItems(id);
            Long userId = authentication != null && authentication.isAuthenticated() ? extractUserId(authentication) : null;
            return ResponseEntity.ok(ApiResponse.ok(convertToDto(list, userId)));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("LIST_GET_ERROR", safeMessage(e))
            );
        }
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a list (owner only)")
    public ResponseEntity<ApiResponse<MovieListDto>> updateList(
            @PathVariable Long id,
            @RequestBody UpdateMovieListRequest request,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            MovieList list = movieListService.updateList(id, userId, request.getTitle(),
                    request.getDescription(), request.getIsPublic());

            return ResponseEntity.ok(ApiResponse.ok(convertToDto(list, userId)));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("LIST_UPDATE_ERROR", safeMessage(e))
            );
        }
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a list (owner only)")
    public ResponseEntity<ApiResponse<Void>> deleteList(
            @PathVariable Long id,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            movieListService.deleteList(id, userId);
            return ResponseEntity.ok(ApiResponse.ok(null, "List deleted successfully"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("LIST_DELETE_ERROR", safeMessage(e))
            );
        }
    }

    @PostMapping("/{id}/items")
    @Operation(summary = "Add a movie to a list")
    public ResponseEntity<ApiResponse<MovieListItemDto>> addMovieToList(
            @PathVariable Long id,
            @RequestBody AddMovieToListRequest request,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            MovieListItem item = movieListService.addMovieToList(id, userId, request.getMovieId(), request.getNote());

            Movie movie = movieRepository.findById(item.getMovieId()).orElse(null);
            MovieListItemDto dto = new MovieListItemDto(item.getId(), item.getMovieId(),
                    item.getPosition(), item.getNote(),
                    movie != null ? movie.getTitle() : null,
                    movie != null ? movie.getPosterUrl() : null,
                    movie != null && movie.getReleaseDate() != null
                            ? movie.getReleaseDate().getYear() : null);
            return ResponseEntity.ok(ApiResponse.ok(dto, "Movie added to list"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("ITEM_ADD_ERROR", safeMessage(e))
            );
        }
    }

    @DeleteMapping("/{id}/items/{movieId}")
    @Operation(summary = "Remove a movie from a list")
    public ResponseEntity<ApiResponse<Void>> removeMovieFromList(
            @PathVariable Long id,
            @PathVariable Long movieId,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            movieListService.removeMovieFromList(id, userId, movieId);
            return ResponseEntity.ok(ApiResponse.ok(null, "Movie removed from list"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("ITEM_REMOVE_ERROR", safeMessage(e))
            );
        }
    }

    @PutMapping("/{id}/reorder")
    @Operation(summary = "Reorder the movies in a list (owner only)")
    public ResponseEntity<ApiResponse<Void>> reorderList(
            @PathVariable Long id,
            @RequestBody ReorderListRequest request,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            // BR-11: the service reorderItems existed but no controller
            // exposed it, so the frontend's drag-and-drop reorder was
            // unwired. Accepts either an ordered list of movie IDs
            // ({movieIds: [...]}) or the frontend's {positions: {movieId:
            // position}} map (sorted by position ascending).
            List<Long> movieIdOrder;
            if (request.getMovieIds() != null && !request.getMovieIds().isEmpty()) {
                movieIdOrder = request.getMovieIds();
            } else if (request.getPositions() != null && !request.getPositions().isEmpty()) {
                movieIdOrder = request.getPositions().entrySet().stream()
                        .sorted(java.util.Map.Entry.comparingByValue())
                        .map(entry -> Long.valueOf(entry.getKey()))
                        .collect(Collectors.toList());
            } else {
                return ResponseEntity.badRequest().body(
                        ApiResponse.error("REORDER_ERROR", "movieIds or positions is required"));
            }
            movieListService.reorderItems(id, userId, movieIdOrder);
            return ResponseEntity.ok(ApiResponse.ok(null, "List reordered"));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("REORDER_ERROR", safeMessage(e))
            );
        }
    }

    @PostMapping("/{id}/like")
    @Operation(summary = "Toggle like on a list")
    public ResponseEntity<ApiResponse<LikeToggleResponse>> toggleLike(
            @PathVariable Long id,
            Authentication authentication) {

        try {
            Long userId = extractUserId(authentication);
            boolean liked = movieListService.toggleLike(id, userId);
            LikeToggleResponse response = new LikeToggleResponse(liked);
            return ResponseEntity.ok(ApiResponse.ok(response));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("LIKE_TOGGLE_ERROR", safeMessage(e))
            );
        }
    }

    @GetMapping("/my")
    @Operation(summary = "Get current user's movie lists")
    public ResponseEntity<ApiResponse<List<MovieListDto>>> getMyLists(Authentication authentication) {
        try {
            Long userId = extractUserId(authentication);
            List<MovieList> lists = movieListService.getUserLists(userId);
            List<MovieListDto> dtos = lists.stream()
                    .map(list -> convertToDto(list, userId))
                    .collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("MY_LISTS_ERROR", safeMessage(e))
            );
        }
    }

    @GetMapping("/trending")
    @Operation(summary = "Get trending public lists")
    public ResponseEntity<ApiResponse<List<MovieListDto>>> getTrendingLists(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) Integer limit,
            Authentication authentication) {

        try {
            int listLimit = limit != null ? limit : (page * size + size);
            List<MovieList> lists = movieListService.getTrendingLists(listLimit);
            Long userId = authentication != null && authentication.isAuthenticated() ? extractUserId(authentication) : null;
            List<MovieListDto> dtos = lists.stream()
                    .skip(page * size)
                    .limit(size)
                    .map(list -> convertToDto(list, userId))
                    .collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("TRENDING_ERROR", safeMessage(e))
            );
        }
    }

    @GetMapping("/user/{userId}")
    @Operation(summary = "Get all lists created by a user")
    public ResponseEntity<ApiResponse<List<MovieListDto>>> getUserLists(
            @PathVariable Long userId,
            Authentication authentication) {

        try {
            List<MovieList> lists = movieListService.getUserLists(userId);
            Long currentUserId = authentication != null && authentication.isAuthenticated() ? extractUserId(authentication) : null;
            List<MovieListDto> dtos = lists.stream()
                    .map(list -> convertToDto(list, currentUserId))
                    .collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("USER_LISTS_ERROR", safeMessage(e))
            );
        }
    }

    @GetMapping("/search")
    @Operation(summary = "Search for public lists by title")
    public ResponseEntity<ApiResponse<List<MovieListDto>>> searchLists(
            @RequestParam String q,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication authentication) {

        try {
            List<MovieList> lists = movieListService.searchLists(q);
            Long userId = authentication != null && authentication.isAuthenticated() ? extractUserId(authentication) : null;
            List<MovieListDto> dtos = lists.stream()
                    .skip(page * size)
                    .limit(size)
                    .map(list -> convertToDto(list, userId))
                    .collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("SEARCH_ERROR", safeMessage(e))
            );
        }
    }

    /**
     * Convert MovieList entity to DTO with items and like status.
     */
    private MovieListDto convertToDto(MovieList list, Long currentUserId) {
        MovieListDto dto = new MovieListDto();
        dto.setId(list.getId());
        dto.setUserId(list.getUserId());
        dto.setTitle(list.getTitle());
        dto.setDescription(list.getDescription());
        dto.setIsPublic(list.getIsPublic());
        dto.setCoverImageUrl(list.getCoverImageUrl());
        dto.setLikeCount(list.getLikeCount());
        dto.setCreatedAt(list.getCreatedAt());
        dto.setUpdatedAt(list.getUpdatedAt());

        // Items were never set: getListWithItems loads the list only, so
        // every list endpoint returned items: null. Load them here so a
        // list shows its movies (empty array when the list has none).
        // BU-10: also enrich each item with the movie's title/poster/year
        // (one batch fetch, not one query per item) and expose the author
        // fields the frontend renders — the page read authorId/authorName/
        // movieCount/viewCount which were never sent, so isOwner was always
        // false and the Add Movies / Edit / Delete buttons never rendered.
        List<MovieListItem> rawItems = movieListService.getListItems(list.getId());
        java.util.Map<Long, Movie> moviesById = movieRepository.findAllById(
                rawItems.stream().map(MovieListItem::getMovieId).collect(Collectors.toList()))
                .stream().collect(Collectors.toMap(Movie::getId, m -> m));
        List<MovieListItemDto> items = rawItems.stream()
                .map(item -> {
                    Movie movie = moviesById.get(item.getMovieId());
                    return new MovieListItemDto(
                            item.getId(), item.getMovieId(), item.getPosition(), item.getNote(),
                            movie != null ? movie.getTitle() : null,
                            movie != null ? movie.getPosterUrl() : null,
                            movie != null && movie.getReleaseDate() != null
                                    ? movie.getReleaseDate().getYear() : null);
                })
                .collect(Collectors.toList());
        dto.setItems(items);
        dto.setMovieCount(items.size());
        dto.setViewCount(0L);
        dto.setAuthorId(list.getUserId());
        dto.setAuthorName(userRepository.findById(list.getUserId())
                .map(u -> u.getName()).orElse("Movie lover"));

        if (currentUserId != null) {
            dto.setLikedByCurrentUser(movieListService.isLikedByUser(list.getId(), currentUserId));
        }

        return dto;
    }

    /**
     * BR-18: never return raw exception text to the client — a DB
     * constraint violation (e.g. creating a list with no title) leaks raw
     * SQL in the message. Our own IllegalArgumentExceptions carry safe,
     * user-facing messages and may be returned; anything else gets a
     * generic message.
     */
    private String safeMessage(Exception e) {
        if (e instanceof IllegalArgumentException) {
            return e.getMessage();
        }
        return "Request failed. Please try again.";
    }

    /**
     * Extract user ID from authentication principal.
     */
    private Long extractUserId(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            throw new IllegalArgumentException("User must be authenticated");
        }

        Object principal = authentication.getPrincipal();
        if (principal instanceof org.springframework.security.core.userdetails.UserDetails ud) {
            String username = ud.getUsername();
            try {
                return Long.parseLong(username);
            } catch (NumberFormatException e) {
                // JWT auth uses email as principal username, not numeric id
                return userRepository.findByEmail(username)
                        .map(u -> u.getId())
                        .orElseThrow(() -> new RuntimeException("Cannot extract user ID from authentication"));
            }
        }
        throw new RuntimeException("Invalid authentication principal");
    }

    // --- Request/Response DTOs ---

    public static class CreateMovieListRequest {
        private String title;
        private String description;
        private Boolean isPublic = false;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public Boolean getIsPublic() { return isPublic; }
        public void setIsPublic(Boolean isPublic) { this.isPublic = isPublic; }
    }

    public static class UpdateMovieListRequest {
        private String title;
        private String description;
        private Boolean isPublic;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public Boolean getIsPublic() { return isPublic; }
        public void setIsPublic(Boolean isPublic) { this.isPublic = isPublic; }
    }

    public static class AddMovieToListRequest {
        private Long movieId;
        private String note;

        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getNote() { return note; }
        public void setNote(String note) { this.note = note; }
    }

    public static class ReorderListRequest {
        // Either form may be supplied; movieIds wins when both are present.
        private java.util.List<Long> movieIds;
        // {movieId: position} — the shape the frontend drag-and-drop sends.
        private java.util.Map<String, Integer> positions;

        public java.util.List<Long> getMovieIds() { return movieIds; }
        public void setMovieIds(java.util.List<Long> movieIds) { this.movieIds = movieIds; }
        public java.util.Map<String, Integer> getPositions() { return positions; }
        public void setPositions(java.util.Map<String, Integer> positions) { this.positions = positions; }
    }

    public static class LikeToggleResponse {
        private boolean liked;

        public LikeToggleResponse(boolean liked) {
            this.liked = liked;
        }

        public boolean isLiked() { return liked; }
        public void setLiked(boolean liked) { this.liked = liked; }
    }
}
