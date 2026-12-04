package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieContentDto;
import com.mopo.dto.api.TmdbVideoDto;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieContentRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.service.TmdbService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Public per-movie "Videos & interviews" reads (P2). No login required —
 * these feed the movie detail page, so they must never redirect to login
 * and never fail the page: an unknown movie or a movie with no content
 * returns an empty list, and a TMDB failure returns an empty video list.
 */
@RestController
@RequestMapping("/api/v1/movies/{movieId}")
@Tag(name = "Movie Content", description = "Per-movie Videos & interviews (P2, public reads)")
public class MovieContentApiController {

    private final MovieRepository movieRepository;
    private final MovieContentRepository movieContentRepository;
    private final TmdbService tmdbService;

    public MovieContentApiController(MovieRepository movieRepository,
                                     MovieContentRepository movieContentRepository,
                                     TmdbService tmdbService) {
        this.movieRepository = movieRepository;
        this.movieContentRepository = movieContentRepository;
        this.tmdbService = tmdbService;
    }

    @GetMapping("/content")
    @Operation(summary = "List curated videos & interviews for one movie, newest first (no login required)")
    public ResponseEntity<ApiResponse<List<MovieContentDto>>> listContent(@PathVariable Long movieId) {
        try {
            List<MovieContentDto> dtos = resolveMovie(movieId)
                    .map(movie -> movieContentRepository.findByMovieIdOrderByCreatedAtDesc(movie.getId()))
                    .orElse(List.of())
                    .stream()
                    .map(MovieContentDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list movie content: " + e.getMessage()));
        }
    }

    @GetMapping("/videos")
    @Operation(summary = "List TMDB official YouTube videos for one movie, official first (no login required)")
    public ResponseEntity<ApiResponse<List<TmdbVideoDto>>> listVideos(@PathVariable Long movieId) {
        try {
            Integer tmdbId = resolveTmdbId(movieId);
            List<TmdbVideoDto> videos = tmdbId == null ? List.of()
                    : tmdbService.getMovieVideos(tmdbId).stream()
                            .map(TmdbVideoDto::from)
                            .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(videos));
        } catch (Exception e) {
            // The movie page must never break on TMDB — degrade to no videos.
            return ResponseEntity.ok(ApiResponse.ok(List.of()));
        }
    }

    /**
     * {movieId} is the local MOPO movie id (what the movie detail page
     * uses). If no local movie has that id, fall back to treating it as a
     * TMDB id, so /movies/635/… works for RRR (TMDB 635) even before the
     * local row is looked up by its own id.
     */
    private Optional<Movie> resolveMovie(Long movieId) {
        Optional<Movie> byId = movieRepository.findById(movieId);
        if (byId.isPresent()) {
            return byId;
        }
        if (movieId >= 0 && movieId <= Integer.MAX_VALUE) {
            return movieRepository.findFirstByTmdbIdOrderByIdAsc(movieId.intValue());
        }
        return Optional.empty();
    }

    /**
     * TMDB id for the /videos call: the local movie's tmdbId when the movie
     * is known (null when it has none — no TMDB call then), otherwise the
     * path id itself, treated as a TMDB id.
     */
    private Integer resolveTmdbId(Long movieId) {
        Optional<Movie> movieOpt = resolveMovie(movieId);
        if (movieOpt.isPresent()) {
            return movieOpt.get().getTmdbId();
        }
        if (movieId >= 0 && movieId <= Integer.MAX_VALUE) {
            return movieId.intValue();
        }
        return null;
    }
}
