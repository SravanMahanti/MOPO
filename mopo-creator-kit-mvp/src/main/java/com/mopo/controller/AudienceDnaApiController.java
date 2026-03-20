package com.mopo.controller;

import com.mopo.service.AudienceDnaService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;

/**
 * API endpoints for audience DNA profiling.
 */
@RestController
@RequestMapping("/api/v1/audience-dna")
@Tag(name = "Audience DNA", description = "Psychographic audience profiling for film marketing")
public class AudienceDnaApiController {

    private final AudienceDnaService audienceDnaService;
    private final Map<Long, AudienceDnaService.AudienceDnaResult> profileCache;

    public AudienceDnaApiController(AudienceDnaService audienceDnaService) {
        this.audienceDnaService = audienceDnaService;
        this.profileCache = new HashMap<>();
    }

    /**
     * Generate an audience DNA profile for a film.
     */
    @PostMapping("/analyze/{movieId}")
    @Operation(
        summary = "Generate audience DNA profile for a film",
        description = "Analyzes a film's characteristics to generate a detailed psychographic profile " +
                     "of primary and secondary audiences, optimal marketing channels, and comparable films."
    )
    public ResponseEntity<?> generateProfile(@PathVariable Long movieId) {
        try {
            AudienceDnaService.AudienceDnaResult result = audienceDnaService.generateAudienceProfile(movieId);

            if (result == null) {
                return ResponseEntity.notFound().build();
            }

            // Cache the result
            profileCache.put(movieId, result);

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
     * Retrieve a cached audience DNA profile.
     */
    @GetMapping("/profiles/{movieId}")
    @Operation(
        summary = "Retrieve cached audience DNA profile",
        description = "Returns a previously generated audience DNA profile for a film."
    )
    public ResponseEntity<?> getProfile(@PathVariable Long movieId) {
        AudienceDnaService.AudienceDnaResult result = profileCache.get(movieId);

        if (result == null) {
            // Try to generate if not cached
            result = audienceDnaService.generateAudienceProfile(movieId);
            if (result == null) {
                return ResponseEntity.notFound().build();
            }
            profileCache.put(movieId, result);
        }

        return ResponseEntity.ok(Map.of(
            "success", true,
            "data", result
        ));
    }
}
