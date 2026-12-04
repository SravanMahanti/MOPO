package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieDataPipelineService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative operations (ADMIN role required)")
public class AdminApiController {

    private static final Logger logger = LoggerFactory.getLogger(AdminApiController.class);

    private final MovieDataPipelineService movieDataPipelineService;
    private final UserRepository userRepository;

    public AdminApiController(MovieDataPipelineService movieDataPipelineService,
                             UserRepository userRepository) {
        this.movieDataPipelineService = movieDataPipelineService;
        this.userRepository = userRepository;
    }

    /**
     * Manually trigger bulk movie import from TMDB across all configured regions.
     * Requires ADMIN role.
     *
     * @return Count of newly imported movies
     */
    @PostMapping("/import-movies")
    @Operation(summary = "Trigger bulk movie import from TMDB (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importMovies(Authentication authentication) {
        // Verify admin access
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }

        try {
            logger.info("Admin initiated manual movie import");
            int importedCount = movieDataPipelineService.bulkImportMoviesByRegion();

            Map<String, Object> result = new HashMap<>();
            result.put("importedCount", importedCount);
            result.put("status", "success");
            result.put("message", String.format("Successfully imported %d new movies from TMDB", importedCount));

            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            logger.error("Movie import failed: {}", e.getMessage(), e);
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("status", "error");
            errorResult.put("message", "Movie import failed: " + e.getMessage());
            return ResponseEntity.status(500)
                    .body(ApiResponse.error(errorResult.toString()));
        }
    }

    /**
     * Manually trigger the full Telugu catalogue import from TMDB.
     * Imports every Telugu-language film (all discover result pages);
     * TMDB ids already in the DB are skipped, so re-running is safe.
     * Requires ADMIN role.
     *
     * @return Count of newly imported movies
     */
    @PostMapping("/import-telugu-movies")
    @Operation(summary = "Trigger full Telugu catalogue import from TMDB (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> importTeluguMovies(Authentication authentication) {
        // Verify admin access
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }

        try {
            logger.info("Admin initiated manual Telugu movie import");
            int importedCount = movieDataPipelineService.importAllTeluguMovies();

            Map<String, Object> result = new HashMap<>();
            result.put("importedCount", importedCount);
            result.put("status", "success");
            result.put("message", String.format("Successfully imported %d new Telugu movies from TMDB", importedCount));

            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            logger.error("Telugu movie import failed: {}", e.getMessage(), e);
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("status", "error");
            errorResult.put("message", "Telugu movie import failed: " + e.getMessage());
            return ResponseEntity.status(500)
                    .body(ApiResponse.error(errorResult.toString()));
        }
    }

    /**
     * Manually trigger delta update of movies from TMDB.
     * Refreshes data for recently modified movies.
     * Requires ADMIN role.
     *
     * @return Count of updated movies
     */
    @PostMapping("/update-movies")
    @Operation(summary = "Trigger delta update of movies from TMDB (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> updateMovies(Authentication authentication) {
        // Verify admin access
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }

        try {
            logger.info("Admin initiated manual movie update");
            int updatedCount = movieDataPipelineService.deltaUpdateMovies();

            Map<String, Object> result = new HashMap<>();
            result.put("updatedCount", updatedCount);
            result.put("status", "success");
            result.put("message", String.format("Successfully updated %d movies from TMDB", updatedCount));

            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            logger.error("Movie update failed: {}", e.getMessage(), e);
            Map<String, Object> errorResult = new HashMap<>();
            errorResult.put("status", "error");
            errorResult.put("message", "Movie update failed: " + e.getMessage());
            return ResponseEntity.status(500)
                    .body(ApiResponse.error(errorResult.toString()));
        }
    }

    /**
     * Check if TMDB API is configured and accessible.
     * Requires ADMIN role.
     */
    @GetMapping("/tmdb-status")
    @Operation(summary = "Check TMDB API configuration status (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> checkTmdbStatus(Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }

        Map<String, Object> result = new HashMap<>();
        result.put("configured", movieDataPipelineService.isConfigured());
        result.put("status", movieDataPipelineService.isConfigured() ? "ready" : "not_configured");

        if (!movieDataPipelineService.isConfigured()) {
            result.put("message", "TMDB API key not configured. Set TMDB_API_KEY environment variable.");
        } else {
            result.put("message", "TMDB API is configured and ready to use");
        }

        return ResponseEntity.ok(ApiResponse.ok(result));
    }

    /**
     * Helper method to check if the authenticated user has ADMIN role.
     */
    private boolean isAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }

        String email = authentication.getName();
        Optional<User> user = userRepository.findByEmail(email);

        if (user.isEmpty()) {
            return false;
        }

        return user.get().getRole() == UserRole.ADMIN;
    }
}
