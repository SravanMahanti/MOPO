package com.mopo.controller.api.v1;

import com.mopo.dto.WatchStatsDto;
import com.mopo.dto.api.ApiResponse;
import com.mopo.service.WatchStatsService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/watch-stats")
@Tag(name = "Watch Stats", description = "User watch history, streaks, and statistics")
public class WatchStatsApiController {

    private final WatchStatsService watchStatsService;

    public WatchStatsApiController(WatchStatsService watchStatsService) {
        this.watchStatsService = watchStatsService;
    }

    @PostMapping("/log/{movieId}")
    @Operation(summary = "Log a movie as watched by current user")
    public ResponseEntity<ApiResponse<Void>> logWatch(
            @PathVariable Long movieId,
            Authentication authentication) {

        try {
            if (authentication == null || !authentication.isAuthenticated()) {
                return ResponseEntity.status(401).body(
                        ApiResponse.error("UNAUTHORIZED", "User must be authenticated")
                );
            }

            // Extract user ID from authentication principal
            Long userId = extractUserId(authentication);
            watchStatsService.logWatch(userId, movieId);

            return ResponseEntity.ok(ApiResponse.ok(null, "Watch logged successfully"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("INVALID_MOVIE", e.getMessage())
            );
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("WATCH_LOG_ERROR", e.getMessage())
            );
        }
    }

    @GetMapping("/me")
    @Operation(summary = "Get current user's watch statistics")
    public ResponseEntity<ApiResponse<WatchStatsDto>> getMyStats(Authentication authentication) {
        try {
            if (authentication == null || !authentication.isAuthenticated()) {
                return ResponseEntity.status(401).body(
                        ApiResponse.error("UNAUTHORIZED", "User must be authenticated")
                );
            }

            Long userId = extractUserId(authentication);
            WatchStatsDto stats = watchStatsService.getStats(userId);

            return ResponseEntity.ok(ApiResponse.ok(stats));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("STATS_ERROR", e.getMessage())
            );
        }
    }

    @GetMapping("/summary")
    @Operation(summary = "Get current user's watch statistics summary (alias for /me)")
    public ResponseEntity<ApiResponse<WatchStatsDto>> getSummary(Authentication authentication) {
        return getMyStats(authentication);
    }

    @GetMapping("/user/{userId}")
    @Operation(summary = "Get public watch statistics for a user")
    public ResponseEntity<ApiResponse<WatchStatsDto>> getUserStats(@PathVariable Long userId) {
        try {
            WatchStatsDto stats = watchStatsService.getStats(userId);
            return ResponseEntity.ok(ApiResponse.ok(stats));
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(
                    ApiResponse.error("STATS_ERROR", e.getMessage())
            );
        }
    }

    /**
     * Extract user ID from authentication principal.
     * Assumes principal contains user ID in some form (adjust as per your User entity).
     */
    private Long extractUserId(Authentication authentication) {
        // This is a simplified extraction. Adjust based on your actual authentication implementation.
        // If using Spring Security's UserDetails, you might use authentication.getPrincipal()
        Object principal = authentication.getPrincipal();
        if (principal instanceof org.springframework.security.core.userdetails.UserDetails) {
            // Get the username and look it up in the database (simplified)
            String username = ((org.springframework.security.core.userdetails.UserDetails) principal).getUsername();
            // For now, we'll just parse if it's a long ID
            try {
                return Long.parseLong(username);
            } catch (NumberFormatException e) {
                // If username is not numeric, you may need additional logic here
                throw new RuntimeException("Cannot extract user ID from authentication");
            }
        }
        throw new RuntimeException("Invalid authentication principal");
    }
}
