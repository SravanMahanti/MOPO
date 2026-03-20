package com.mopo.controller;

import com.mopo.service.RevenueWaterfallService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * API endpoints for Revenue Waterfall Transparency Tracker
 */
@RestController
@RequestMapping("/api/v1/revenue-waterfall")
@Tag(name = "Revenue Waterfall", description = "Revenue transparency and deal fairness analysis")
public class RevenueWaterfallApiController {

    private final RevenueWaterfallService service;

    public RevenueWaterfallApiController(RevenueWaterfallService service) {
        this.service = service;
    }

    /**
     * Calculate revenue waterfall from input parameters
     */
    @PostMapping("/calculate")
    @Operation(
        summary = "Calculate revenue waterfall breakdown",
        description = "Calculates how film revenue flows through distributor fees, production costs, " +
                     "and reaches the producer. Includes AI fairness analysis."
    )
    public ResponseEntity<?> calculateWaterfall(
            @RequestBody RevenueWaterfallService.WaterfallInput input,
            Authentication auth) {
        try {
            if (input.totalRevenue == null || input.distributorFee == null) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Missing required fields: totalRevenue, distributorFee"
                ));
            }

            RevenueWaterfallService.WaterfallResult result = service.calculateWaterfall(1L, input);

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
     * Get saved waterfalls for a movie
     */
    @GetMapping("/movie/{movieId}")
    @Operation(
        summary = "Get saved waterfall analyses for a movie",
        description = "Returns all waterfall analyses previously saved for a specific film."
    )
    public ResponseEntity<?> getMovieWaterfalls(@PathVariable Long movieId) {
        try {
            var waterfalls = service.getWaterfallsByMovie(movieId);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", waterfalls
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /**
     * Analyze deal fairness
     */
    @PostMapping("/analyze-fairness")
    @Operation(
        summary = "AI analysis of deal fairness",
        description = "Uses AI to evaluate whether deal terms are fair compared to industry standards. " +
                     "Highlights red flags and equity concerns."
    )
    public ResponseEntity<?> analyzeFairness(
            @RequestBody RevenueWaterfallService.WaterfallResult result) {
        try {
            String insight = service.analyzeDealFairness(result);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "insight", insight
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /**
     * Save waterfall analysis
     */
    @PostMapping("/save")
    @Operation(
        summary = "Save waterfall analysis",
        description = "Persists a waterfall calculation for future reference and audit trails."
    )
    public ResponseEntity<?> saveWaterfall(
            @RequestParam Long movieId,
            @RequestBody RevenueWaterfallService.WaterfallInput input,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            RevenueWaterfallService.WaterfallResult result = service.calculateWaterfall(movieId, input);
            var saved = service.saveWaterfall(movieId, userId, result, input);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", saved
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    private Long extractUserId(Authentication auth) {
        // Extract user ID from authentication token or context
        // For now, return 1 as placeholder
        return 1L;
    }
}
