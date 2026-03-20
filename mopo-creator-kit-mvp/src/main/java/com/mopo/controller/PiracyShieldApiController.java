package com.mopo.controller;

import com.mopo.service.PiracyShieldService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * API endpoints for Piracy Shield protection system
 */
@RestController
@RequestMapping("/api/v1/piracy-shield")
@Tag(name = "Piracy Shield", description = "Pre-release piracy risk assessment and protection planning")
public class PiracyShieldApiController {

    private final PiracyShieldService service;

    public PiracyShieldApiController(PiracyShieldService service) {
        this.service = service;
    }

    /**
     * Assess piracy risk for a film
     */
    @PostMapping("/assess/{movieId}")
    @Operation(
        summary = "Assess piracy risk for a film",
        description = "Analyzes a film's characteristics (cast, genre, release date, distribution) " +
                     "to calculate piracy risk score and generate actionable recommendations."
    )
    public ResponseEntity<?> assessRisk(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            PiracyShieldService.PiracyRiskAssessment assessment = service.assessPiracyRisk(movieId);

            Long userId = extractUserId(auth);
            service.saveAssessment(movieId, userId, assessment);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", assessment
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /**
     * Get saved piracy reports for a movie
     */
    @GetMapping("/reports/{movieId}")
    @Operation(
        summary = "Get piracy assessment reports for a movie",
        description = "Returns all piracy risk assessments previously generated for a film."
    )
    public ResponseEntity<?> getReports(@PathVariable Long movieId) {
        try {
            var reports = service.getReportsByMovie(movieId);
            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", reports
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /**
     * Generate protection plan for a film
     */
    @PostMapping("/protection-plan/{movieId}")
    @Operation(
        summary = "Generate comprehensive protection plan",
        description = "Creates a detailed anti-piracy protection strategy including watermarking, " +
                     "screening protocols, distribution optimization, and takedown procedures."
    )
    public ResponseEntity<?> generatePlan(@PathVariable Long movieId) {
        try {
            PiracyShieldService.ProtectionPlan plan = service.generateProtectionPlan(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", plan
            ));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    /**
     * Get specific risk timeline for a film
     */
    @GetMapping("/risk-timeline/{movieId}")
    @Operation(
        summary = "Get risk timeline for a film",
        description = "Returns the piracy risk timeline showing how risk escalates approaching release."
    )
    public ResponseEntity<?> getRiskTimeline(@PathVariable Long movieId) {
        try {
            PiracyShieldService.PiracyRiskAssessment assessment = service.assessPiracyRisk(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", Map.of(
                    "movieId", movieId,
                    "riskScore", assessment.riskScore,
                    "riskLevel", assessment.riskLevel,
                    "timeline", assessment.timeline
                )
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
