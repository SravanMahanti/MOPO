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
     */
    @PostMapping("/analyze")
    @Operation(
        summary = "Analyze release timing for a film",
        description = "Provides AI-powered recommendations for optimal release windows based on genre, region, " +
                     "seasonal trends, and competitive landscape."
    )
    public ResponseEntity<?> analyzeReleaseTiming(
            @RequestParam String movieTitle,
            @RequestParam String genre,
            @RequestParam(defaultValue = "GLOBAL") String region,
            @RequestParam(required = false) Integer preferredMonth) {

        try {
            ReleaseTimingService.ReleaseTimingResult result = releaseTimingService.analyzeReleaseTiming(
                movieTitle, genre, region, preferredMonth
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
