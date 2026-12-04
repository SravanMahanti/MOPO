package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.MovieDto;
import com.mopo.repository.MovieRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/**
 * IMDb item 6 — person pages (backend): filmography for a cast member,
 * from the TMDB cast data MOPO already stores per movie (plain cast
 * string, matched case-insensitively). The frontend links cast names on
 * the movie page here.
 */
@RestController
@RequestMapping("/api/v1/people")
@Tag(name = "People", description = "Cast filmography lookup")
public class PeopleApiController {

    private final MovieRepository movieRepository;

    public PeopleApiController(MovieRepository movieRepository) {
        this.movieRepository = movieRepository;
    }

    @GetMapping
    @Operation(summary = "Movies featuring a person (cast search)")
    public ResponseEntity<ApiResponse<List<MovieDto>>> findByName(
            @RequestParam(required = false) String name) {
        if (name == null || name.trim().length() < 2) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("name query of at least 2 characters is required"));
        }
        List<MovieDto> movies = movieRepository
                .findByCastContainingIgnoreCaseOrderByReleaseDateDesc(name.trim())
                .stream()
                .limit(50)
                .map(MovieDto::from)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(movies));
    }
}
