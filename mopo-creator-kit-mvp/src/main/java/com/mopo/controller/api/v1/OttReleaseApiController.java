package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.OttReleasesResponse;
import com.mopo.service.OttReleaseService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Weekly Telugu OTT releases (public page /ott-releases). Anonymous read:
 * the page must never bounce a visitor to login, so this endpoint is
 * permitAll in SecurityConfig and never throws — on any failure it
 * returns a 400 with the curated list unavailable, and the page shows
 * its error state with a retry.
 */
@RestController
@RequestMapping("/api/v1/ott-releases")
@Tag(name = "OTT Releases", description = "Weekly Telugu OTT premieres, grouped by platform")
public class OttReleaseApiController {

    private final OttReleaseService ottReleaseService;

    public OttReleaseApiController(OttReleaseService ottReleaseService) {
        this.ottReleaseService = ottReleaseService;
    }

    @GetMapping
    @Operation(summary = "Weekly OTT releases, grouped by platform")
    public ResponseEntity<ApiResponse<OttReleasesResponse>> getWeeklyReleases() {
        try {
            return ResponseEntity.ok(ApiResponse.ok(ottReleaseService.getWeeklyReleases()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to load OTT releases: " + e.getMessage()));
        }
    }
}
