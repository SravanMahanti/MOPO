package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieContentDto;
import com.mopo.dto.api.MovieDto;
import com.mopo.entity.ActorMagicLink;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieContent;
import com.mopo.entity.MovieContentType;
import com.mopo.entity.User;
import com.mopo.repository.ActorMagicLinkRepository;
import com.mopo.repository.MovieContentRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.service.MovieContentService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Verified-actor posting page (P1c). No signup, no password, no dashboard:
 * the actor opens a single-use magic link MOPO sent to their verified
 * contact. The link is the authentication — the token is checked on every
 * call (exists, not used, not expired). The actor can only post to movies
 * they are in (TMDB cast check, case-insensitive); actors may NOT create
 * campaigns/giveaways in this round — those stay producer-side.
 */
@RestController
@RequestMapping("/api/v1/actor-post")
@Tag(name = "Actor Post", description = "Verified-actor direct promotion via magic link (no login)")
public class ActorPostApiController {

    private final ActorMagicLinkRepository magicLinkRepository;
    private final MovieRepository movieRepository;
    private final MovieContentRepository movieContentRepository;
    private final MovieContentService movieContentService;

    public ActorPostApiController(ActorMagicLinkRepository magicLinkRepository,
                                  MovieRepository movieRepository,
                                  MovieContentRepository movieContentRepository,
                                  MovieContentService movieContentService) {
        this.magicLinkRepository = magicLinkRepository;
        this.movieRepository = movieRepository;
        this.movieContentRepository = movieContentRepository;
        this.movieContentService = movieContentService;
    }

    @GetMapping
    @Operation(summary = "Validate a magic link; returns the actor and the movies they are in")
    public ResponseEntity<ApiResponse<Map<String, Object>>> validateLink(@RequestParam String token) {
        try {
            ActorMagicLink link = requireValidLink(token);
            if (link == null) {
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("This link is invalid, already used, or expired"));
            }
            User actor = link.getUser();
            List<MovieDto> movies = movieRepository
                    .findByCastContainingIgnoreCaseOrderByReleaseDateDesc(actor.getName())
                    .stream().map(MovieDto::from).collect(Collectors.toList());

            Map<String, Object> actorData = new LinkedHashMap<>();
            actorData.put("id", actor.getId());
            actorData.put("name", actor.getName());
            actorData.put("verified", actor.isVerified());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("actor", actorData);
            data.put("movies", movies);
            data.put("expiresAt", link.getExpiresAt());
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to validate link: " + e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Post a promotion as the verified actor (single-use link)")
    public ResponseEntity<ApiResponse<MovieContentDto>> postContent(
            @RequestParam String token,
            @RequestBody ActorPostForm form) {
        try {
            ActorMagicLink link = requireValidLink(token);
            if (link == null) {
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("This link is invalid, already used, or expired"));
            }
            if (form == null || form.getMovieId() == null
                    || form.getTitle() == null || form.getTitle().isBlank()
                    || form.getType() == null || form.getType().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("movieId, type and title are required"));
            }
            Optional<Movie> movieOpt = movieRepository.findById(form.getMovieId());
            if (movieOpt.isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Movie not found"));
            }
            Movie movie = movieOpt.get();
            User actor = link.getUser();
            if (!isInCast(movie, actor.getName())) {
                return ResponseEntity.status(403)
                        .body(ApiResponse.error("You can only promote movies you are in"));
            }
            MovieContentType type;
            try {
                type = MovieContentType.valueOf(form.getType());
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Unknown type: " + form.getType()));
            }
            String url = form.getUrl() != null ? form.getUrl() : form.getYoutubeUrl();
            MovieContent content = movieContentService.createContent(
                    movie, type, form.getTitle(), url, form.getSource(),
                    form.getDurationSeconds(), actor, true);
            link.setUsed(true);
            magicLinkRepository.save(link);
            return ResponseEntity.ok(ApiResponse.ok(
                    MovieContentDto.from(content), "Posted as verified actor."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to post: " + e.getMessage()));
        }
    }

    private ActorMagicLink requireValidLink(String token) {
        if (token == null || token.isBlank()) {
            return null;
        }
        return magicLinkRepository.findByToken(token)
                .filter(ActorMagicLink::isValid)
                .orElse(null);
    }

    /** TMDB cast check: the movie's cast string must contain the actor's name. */
    private boolean isInCast(Movie movie, String actorName) {
        if (movie.getCast() == null || actorName == null) {
            return false;
        }
        return movie.getCast().toLowerCase().contains(actorName.toLowerCase());
    }

    public static class ActorPostForm {
        private Long movieId;
        private String type;
        private String title;
        private String url;
        /** Backwards-compatible alias for url (YouTube links). */
        private String youtubeUrl;
        private String source;
        private Integer durationSeconds;

        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getYoutubeUrl() { return youtubeUrl; }
        public void setYoutubeUrl(String youtubeUrl) { this.youtubeUrl = youtubeUrl; }
        public String getSource() { return source; }
        public void setSource(String source) { this.source = source; }
        public Integer getDurationSeconds() { return durationSeconds; }
        public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    }
}
