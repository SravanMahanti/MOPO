package com.mopo.controller;

import com.mopo.service.ReleaseTimingService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * API endpoints for AI-powered release timing optimization.
 */
@RestController
@RequestMapping("/api/v1/release-timing")
@Tag(name = "Release Timing", description = "AI-powered release timing optimizer for film distribution")
public class ReleaseTimingApiController {

    private final ReleaseTimingService releaseTimingService;

    public ReleaseTimingApiController(ReleaseTimingService releaseTimingService) {
        this.releaseTimingService = releaseTimingService;
    }

    /**
     * Analyze release timing and get recommendations.
     *
     * <p>JSON body (Phase 2, WS3): the Next.js page sends JSON, and the old
     * @RequestParam contract returned 400 for every call from the page.
     * The page now sends the selected movie's title/genre (looked up from
     * the movie search) instead of the movieId/targetMarkets/budgetRange
     * it used to send, which no backend field ever accepted.</p>
     */
    @PostMapping("/analyze")
    @Operation(
        summary = "Analyze release timing for a film",
        description = "Provides AI-powered recommendations for optimal release windows based on genre, region, " +
                     "seasonal trends, and competitive landscape."
    )
    public ResponseEntity<?> analyzeReleaseTiming(@RequestBody ReleaseTimingRequest request) {

        try {
            if (request == null || request.getMovieTitle() == null || request.getMovieTitle().isBlank()
                    || request.getGenre() == null || request.getGenre().isBlank()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "movieTitle and genre are required"
                ));
            }
            String region = request.getRegion() == null || request.getRegion().isBlank()
                    ? "GLOBAL" : request.getRegion();
            ReleaseTimingService.ReleaseTimingResult result = releaseTimingService.analyzeReleaseTiming(
                request.getMovieTitle(), request.getGenre(), region, request.getPreferredMonth()
            );

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", result
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /** JSON body for POST /api/v1/release-timing/analyze (Phase 2, WS3). */
    public static class ReleaseTimingRequest {
        private String movieTitle;
        private String genre;
        private String region;
        private Integer preferredMonth;

        public String getMovieTitle() { return movieTitle; }
        public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
        public String getGenre() { return genre; }
        public void setGenre(String genre) { this.genre = genre; }
        public String getRegion() { return region; }
        public void setRegion(String region) { this.region = region; }
        public Integer getPreferredMonth() { return preferredMonth; }
        public void setPreferredMonth(Integer preferredMonth) { this.preferredMonth = preferredMonth; }
    }

    /**
     * Get regional release calendar with busy/open windows.
     */
    @GetMapping("/calendar/{region}")
    @Operation(
        summary = "Get release calendar for a region",
        description = "Returns upcoming releases and identifies busy/open windows for the next 6 months."
    )
    public ResponseEntity<?> getRegionalCalendar(@PathVariable String region) {
        try {
            Map<String, Object> calendar = releaseTimingService.getRegionCalendar(region);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", calendar
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }
}
