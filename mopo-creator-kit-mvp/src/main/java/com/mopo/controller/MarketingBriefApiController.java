package com.mopo.controller;

import com.mopo.entity.MarketingBrief;
import com.mopo.repository.UserRepository;
import com.mopo.service.MarketingBriefService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import com.fasterxml.jackson.annotation.JsonAlias;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * API endpoints for AI Marketing Brief Generator
 */
@RestController
@RequestMapping("/api/v1/marketing-brief")
@Tag(name = "Marketing Brief Generator", description = "AI-powered marketing strategy generation for films")
public class MarketingBriefApiController {

    @Autowired
    private MarketingBriefService briefService;

    @Autowired
    private UserRepository userRepository;

    /**
     * Generate a new marketing brief for a movie
     */
    @PostMapping("/generate/{movieId}")
    @Operation(
        summary = "Generate AI marketing brief",
        description = "Creates a comprehensive marketing strategy brief for a film based on movie metadata, " +
                     "budget, target regions, release date, and distribution type. Uses AI to generate " +
                     "audience targeting, messaging, channel strategy, and KPIs."
    )
    public ResponseEntity<?> generateBrief(
            @PathVariable Long movieId,
            @RequestBody GenerateBriefRequest request,
            Authentication auth) {
        try {
            // Validate input
            if (request.budget == null || request.budget.compareTo(BigDecimal.ZERO) <= 0) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Budget must be greater than 0"
                ));
            }

            if (request.targetRegions == null || request.targetRegions.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "At least one target region must be specified"
                ));
            }

            if (request.releaseDate == null || request.releaseDate.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Release date is required"
                ));
            }

            if (request.distributionType == null || request.distributionType.isBlank()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Distribution type is required (THEATRICAL, STREAMING, or HYBRID)"
                ));
            }

            // Extract user ID from authentication
            Long userId = extractUserId(auth);

            // Create input DTO
            MarketingBriefService.MarketingBriefInput input = new MarketingBriefService.MarketingBriefInput(
                request.budget,
                request.targetRegions,
                request.releaseDate,
                request.distributionType
            );

            // Generate brief
            MarketingBrief brief = briefService.generateMarketingBrief(movieId, userId, input);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Marketing brief generated successfully",
                "data", brief
            ));

        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "error", "Error generating brief: " + e.getMessage()
            ));
        }
    }

    /**
     * Get all briefs for a movie
     */
    @GetMapping("/movie/{movieId}")
    @Operation(
        summary = "Get briefs for a movie",
        description = "Retrieves all saved marketing briefs for a specific film, ordered by creation date (newest first)."
    )
    public ResponseEntity<?> getMovieBriefs(@PathVariable Long movieId) {
        try {
            List<MarketingBrief> briefs = briefService.getBriefsByMovie(movieId);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "count", briefs.size(),
                "data", briefs
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "error", "Error retrieving briefs: " + e.getMessage()
            ));
        }
    }

    /**
     * Get a specific brief
     */
    @GetMapping("/{briefId}")
    @Operation(
        summary = "Get a specific marketing brief",
        description = "Retrieves a single marketing brief by ID."
    )
    public ResponseEntity<?> getBrief(@PathVariable Long briefId) {
        try {
            Optional<MarketingBrief> brief = briefService.getBrief(briefId);
            if (brief.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", brief.get()
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "error", "Error retrieving brief: " + e.getMessage()
            ));
        }
    }

    /**
     * Export brief for PDF generation (future enhancement)
     */
    @PostMapping("/export/{briefId}")
    @Operation(
        summary = "Mark brief for export",
        description = "Marks a brief for PDF export. Returns the brief data formatted for PDF generation."
    )
    public ResponseEntity<?> exportBrief(@PathVariable Long briefId, Authentication auth) {
        try {
            Optional<MarketingBrief> brief = briefService.getBrief(briefId);
            if (brief.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Brief ready for export",
                "data", brief.get()
            ));
        } catch (Exception e) {
            return ResponseEntity.internalServerError().body(Map.of(
                "success", false,
                "error", "Error exporting brief: " + e.getMessage()
            ));
        }
    }

    /**
     * Extract user ID from Authentication principal.
     * UN-2: the old code did Long.valueOf(auth.getName()), but the JWT
     * principal name is the user's EMAIL, not a numeric id — so it always
     * threw NumberFormatException and fell back to userId 1, and every
     * marketing brief was saved under user 1 no matter who generated it.
     * Look the user up by email instead.
     */
    private Long extractUserId(Authentication auth) {
        if (auth != null && auth.getName() != null) {
            String name = auth.getName();
            try {
                return Long.valueOf(name);
            } catch (NumberFormatException e) {
                // JWT auth uses email as principal name.
                return userRepository.findByEmail(name)
                        .map(u -> u.getId())
                        .orElseThrow(() -> new IllegalArgumentException("User not found: " + name));
            }
        }
        throw new IllegalArgumentException("User must be authenticated");
    }

    // Request/Response DTOs

    public static class GenerateBriefRequest {
        @JsonAlias({ "campaignBudget" })
        public BigDecimal budget;
        public List<String> targetRegions;
        public String releaseDate;
        public String distributionType;

        public GenerateBriefRequest() {
        }

        public GenerateBriefRequest(BigDecimal budget, List<String> targetRegions,
                                   String releaseDate, String distributionType) {
            this.budget = budget;
            this.targetRegions = targetRegions;
            this.releaseDate = releaseDate;
            this.distributionType = distributionType;
        }

        // Getters and Setters
        public BigDecimal getBudget() {
            return budget;
        }

        public void setBudget(BigDecimal budget) {
            this.budget = budget;
        }

        public List<String> getTargetRegions() {
            return targetRegions;
        }

        public void setTargetRegions(List<String> targetRegions) {
            this.targetRegions = targetRegions;
        }

        public String getReleaseDate() {
            return releaseDate;
        }

        public void setReleaseDate(String releaseDate) {
            this.releaseDate = releaseDate;
        }

        public String getDistributionType() {
            return distributionType;
        }

        public void setDistributionType(String distributionType) {
            this.distributionType = distributionType;
        }
    }
}
