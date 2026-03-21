package com.mopo.controller;

import com.mopo.entity.RightsClearance;
import com.mopo.service.RightsClearanceService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * REST API endpoints for AI-powered film rights clearance analysis.
 * Analyzes chain of title, territorial rights, music licensing, and talent contracts.
 */
@RestController
@RequestMapping("/api/v1/rights-clearance")
@Tag(name = "Rights Clearance", description = "AI-powered film rights clearance and chain of title verification")
public class RightsClearanceApiController {

    private final RightsClearanceService rightsClearanceService;

    public RightsClearanceApiController(RightsClearanceService rightsClearanceService) {
        this.rightsClearanceService = rightsClearanceService;
    }

    /**
     * Request a new rights clearance analysis for a film.
     * Analyzes chain of title, territorial rights, music licensing, talent contracts.
     */
    @PostMapping("/analyze")
    @Operation(
        summary = "Analyze film rights clearance",
        description = "Initiates an AI-powered analysis of a film's chain of title, territorial rights, " +
                     "music licensing status, talent contracts, and other clearance factors. " +
                     "Returns overall clearance score (0-100) and risk level."
    )
    public ResponseEntity<?> analyzeRights(
            @RequestBody RightsClearanceRequest request,
            Authentication authentication) {
        try {
            if (request.getMovieId() == null) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "movieId is required"
                ));
            }

            if (request.getTerritories() == null || request.getTerritories().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "territories list is required"
                ));
            }

            if (request.getRightsTypes() == null || request.getRightsTypes().isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "rightsTypes list is required"
                ));
            }

            Long userId = extractUserId(authentication);

            RightsClearance analysis = rightsClearanceService.analyzeRights(
                request.getMovieId(),
                request.getTerritories(),
                request.getRightsTypes(),
                userId
            );

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", formatAnalysisResponse(analysis)
            ));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "error", "Analysis failed: " + e.getMessage()
            ));
        }
    }

    /**
     * Retrieve a specific clearance analysis by ID.
     */
    @GetMapping("/{id}")
    @Operation(
        summary = "Get rights clearance analysis",
        description = "Retrieves a previously completed rights clearance analysis by ID."
    )
    public ResponseEntity<?> getAnalysis(@PathVariable Long id) {
        Optional<RightsClearance> analysis = rightsClearanceService.getAnalysis(id);

        if (analysis.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(Map.of(
            "success", true,
            "data", formatAnalysisResponse(analysis.get())
        ));
    }

    /**
     * Get clearance analysis result as structured JSON.
     */
    @GetMapping("/{id}/result")
    @Operation(
        summary = "Get detailed analysis result",
        description = "Returns the detailed structured JSON analysis result including all findings."
    )
    public ResponseEntity<?> getAnalysisResult(@PathVariable Long id) {
        Optional<RightsClearance> analysis = rightsClearanceService.getAnalysis(id);

        if (analysis.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        Optional<?> jsonResult = rightsClearanceService.getAnalysisAsJson(id);

        if (jsonResult.isEmpty()) {
            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", Map.of(
                    "error", "Result not yet available or parsing failed"
                )
            ));
        }

        return ResponseEntity.ok(Map.of(
            "success", true,
            "data", jsonResult.get()
        ));
    }

    /**
     * Get user's analysis history.
     */
    @GetMapping("/history")
    @Operation(
        summary = "Get user's clearance analysis history",
        description = "Returns all rights clearance analyses performed by the authenticated user."
    )
    public ResponseEntity<?> getHistory(Authentication authentication) {
        Long userId = extractUserId(authentication);
        List<RightsClearance> history = rightsClearanceService.getHistoryByUser(userId);

        List<Map<String, Object>> formattedHistory = history.stream()
            .map(this::formatAnalysisResponse)
            .toList();

        return ResponseEntity.ok(Map.of(
            "success", true,
            "data", formattedHistory,
            "count", formattedHistory.size()
        ));
    }

    /**
     * Get most recent analysis for a specific movie.
     */
    @GetMapping("/movie/{movieId}/latest")
    @Operation(
        summary = "Get latest analysis for a movie",
        description = "Returns the most recent rights clearance analysis for a specific film."
    )
    public ResponseEntity<?> getLatestForMovie(@PathVariable Long movieId) {
        Optional<RightsClearance> analysis = rightsClearanceService.getMostRecentForMovie(movieId);

        if (analysis.isEmpty()) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(Map.of(
            "success", true,
            "data", formatAnalysisResponse(analysis.get())
        ));
    }

    // ---- Helper Methods ----

    private Long extractUserId(Authentication authentication) {
        if (authentication != null && authentication.getPrincipal() instanceof UserDetails) {
            UserDetails userDetails = (UserDetails) authentication.getPrincipal();
            // In a real app, map username to user ID
            return userDetails.getUsername().hashCode() & 0x7fffffffL;
        }
        return 1L; // Default fallback
    }

    private Map<String, Object> formatAnalysisResponse(RightsClearance analysis) {
        Map<String, Object> response = new HashMap<>();
        response.put("id", analysis.getId());
        response.put("movieId", analysis.getMovieId());
        response.put("movieTitle", analysis.getMovieTitle());
        response.put("status", analysis.getStatus().toString());
        response.put("overallScore", analysis.getOverallScore());
        response.put("riskLevel", analysis.getRiskLevel() != null ? analysis.getRiskLevel().toString() : null);
        response.put("territoriesAnalyzed", rightsClearanceService.deserializeList(analysis.getTerritoriesAnalyzed()));
        response.put("rightsTypesChecked", rightsClearanceService.deserializeList(analysis.getRightsTypesChecked()));
        response.put("createdAt", analysis.getCreatedAt());
        response.put("completedAt", analysis.getCompletedAt());

        return response;
    }

    /**
     * Request DTO for rights clearance analysis.
     */
    public static class RightsClearanceRequest {
        private Long movieId;
        private List<String> territories;
        private List<String> rightsTypes;

        public Long getMovieId() {
            return movieId;
        }

        public void setMovieId(Long movieId) {
            this.movieId = movieId;
        }

        public List<String> getTerritories() {
            return territories;
        }

        public void setTerritories(List<String> territories) {
            this.territories = territories;
        }

        public List<String> getRightsTypes() {
            return rightsTypes;
        }

        public void setRightsTypes(List<String> rightsTypes) {
            this.rightsTypes = rightsTypes;
        }
    }
}
