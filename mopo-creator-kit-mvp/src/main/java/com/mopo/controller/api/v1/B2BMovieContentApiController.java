package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieContentDto;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieContent;
import com.mopo.entity.MovieContentType;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieContentRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Optional;

/**
 * B2B management of per-movie "Videos & interviews" (P2). Studios paste a
 * YouTube or Instagram link — MOPO stores only the link and embeds it.
 * Instagram URLs are validated by {@link MovieContentService} (only
 * instagram.com/p|reel|tv embed).
 */
@RestController
@RequestMapping("/api/v1/b2b")
@Tag(name = "B2B Movie Content", description = "Per-movie Videos & interviews management for studios (P2)")
public class B2BMovieContentApiController {

    private final MovieRepository movieRepository;
    private final MovieContentRepository movieContentRepository;
    private final MovieContentService movieContentService;
    private final UserRepository userRepository;

    public B2BMovieContentApiController(MovieRepository movieRepository,
                                        MovieContentRepository movieContentRepository,
                                        MovieContentService movieContentService,
                                        UserRepository userRepository) {
        this.movieRepository = movieRepository;
        this.movieContentRepository = movieContentRepository;
        this.movieContentService = movieContentService;
        this.userRepository = userRepository;
    }

    private boolean isB2bOrAdmin(User user) {
        return user.getRole() == UserRole.B2B_USER || user.getRole() == UserRole.ADMIN;
    }

    private User requireB2bUser(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private boolean ownsOrAdmin(MovieContent content, User user) {
        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }
        return content.getAddedBy() != null && content.getAddedBy().getId().equals(user.getId());
    }

    @PostMapping("/movies/{movieId}/content")
    @Operation(summary = "Add a video/interview link to a movie (B2B_USER or ADMIN)")
    public ResponseEntity<ApiResponse<MovieContentDto>> createContent(
            @PathVariable Long movieId,
            @RequestBody MovieContentForm form,
            Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            if (form == null || form.getType() == null || form.getType().isBlank()
                    || form.getTitle() == null || form.getTitle().isBlank()
                    || form.getUrl() == null || form.getUrl().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("type, title and url are required"));
            }
            Optional<Movie> movieOpt = movieRepository.findById(movieId);
            if (movieOpt.isEmpty() && movieId >= 0 && movieId <= Integer.MAX_VALUE) {
                movieOpt = movieRepository.findFirstByTmdbIdOrderByIdAsc(movieId.intValue());
            }
            if (movieOpt.isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Movie not found"));
            }
            MovieContentType type;
            try {
                type = MovieContentType.valueOf(form.getType());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Unknown type: " + form.getType()));
            }
            MovieContent content = movieContentService.createContent(
                    movieOpt.get(), type, form.getTitle(), form.getUrl(),
                    form.getSource(), form.getDurationSeconds(), user, false);
            return ResponseEntity.ok(ApiResponse.ok(
                    MovieContentDto.from(content), "Content added."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to add content: " + e.getMessage()));
        }
    }

    @DeleteMapping("/content/{id}")
    @Operation(summary = "Delete one content item (owner B2B_USER or ADMIN)")
    public ResponseEntity<ApiResponse<Void>> deleteContent(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            Optional<MovieContent> contentOpt = movieContentRepository.findById(id);
            if (contentOpt.isEmpty() || !ownsOrAdmin(contentOpt.get(), user)) {
                return ResponseEntity.notFound().build();
            }
            movieContentRepository.delete(contentOpt.get());
            return ResponseEntity.ok(ApiResponse.ok(null, "Content deleted."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to delete content: " + e.getMessage()));
        }
    }

    public static class MovieContentForm {
        private String type;
        private String title;
        private String url;
        private String source;
        private Integer durationSeconds;

        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getSource() { return source; }
        public void setSource(String source) { this.source = source; }
        public Integer getDurationSeconds() { return durationSeconds; }
        public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    }
}
