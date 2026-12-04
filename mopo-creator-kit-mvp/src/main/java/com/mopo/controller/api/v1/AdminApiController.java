package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.ActorMagicLink;
import com.mopo.entity.MovieQuote;
import com.mopo.entity.MovieTrivia;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.ActorMagicLinkRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieDataPipelineService;
import com.mopo.service.MovieExtrasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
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
    private final ActorMagicLinkRepository magicLinkRepository;
    private final MovieExtrasService extrasService;

    /** Magic links live 7 days and are single-use. */
    private static final int MAGIC_LINK_DAYS = 7;

    /** Frontend page the magic link opens (built by the frontend agent). */
    private static final String ACTOR_POST_URL = "https://mopo-mu.vercel.app/actor-post?token=";

    public AdminApiController(MovieDataPipelineService movieDataPipelineService,
                             UserRepository userRepository,
                             ActorMagicLinkRepository magicLinkRepository,
                             MovieExtrasService extrasService) {
        this.movieDataPipelineService = movieDataPipelineService;
        this.userRepository = userRepository;
        this.magicLinkRepository = magicLinkRepository;
        this.extrasService = extrasService;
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
     * Mark a user as a MOPO-verified actor (P1c). Verification is manual, by
     * the MOPO team only — live check from the actor's own public account
     * plus a TMDB cast match — and is never self-serve. Verifying sets the
     * {@code verified} flag and the VERIFIED_ACTOR role; un-verifying clears
     * the flag and returns a VERIFIED_ACTOR to B2C_USER.
     */
    @PostMapping("/users/{id}/verify")
    @Operation(summary = "Verify / un-verify a user as an actor (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> verifyUser(
            @PathVariable Long id,
            @RequestBody(required = false) Map<String, Object> body,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        Optional<User> userOpt = userRepository.findById(id);
        if (userOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        boolean verified = body == null || body.get("verified") == null
                || Boolean.TRUE.equals(body.get("verified"));
        User user = userOpt.get();
        user.setVerified(verified);
        if (verified) {
            user.setRole(UserRole.VERIFIED_ACTOR);
        } else if (user.getRole() == UserRole.VERIFIED_ACTOR) {
            user.setRole(UserRole.B2C_USER);
        }
        userRepository.save(user);

        Map<String, Object> result = new HashMap<>();
        result.put("id", user.getId());
        result.put("name", user.getName());
        result.put("email", user.getEmail());
        result.put("verified", user.isVerified());
        result.put("role", user.getRole().name());
        return ResponseEntity.ok(ApiResponse.ok(result,
                verified ? "User verified as an actor." : "Actor verification removed."));
    }

    /**
     * Create a single-use magic link for a verified actor (P1c). The link
     * goes only to the actor's verified contact (manager email / verified
     * social DM) and expires after 7 days. The link is returned in this
     * response only — never written to files or chat.
     */
    @PostMapping("/actors/{id}/magic-link")
    @Operation(summary = "Create a magic posting link for a verified actor (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> createMagicLink(
            @PathVariable Long id,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        Optional<User> userOpt = userRepository.findById(id);
        if (userOpt.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        User actor = userOpt.get();
        if (!actor.isVerified()) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("User is not a verified actor. Verify them first."));
        }
        ActorMagicLink link = new ActorMagicLink(actor, LocalDateTime.now().plusDays(MAGIC_LINK_DAYS));
        magicLinkRepository.save(link);

        Map<String, Object> result = new HashMap<>();
        result.put("actorId", actor.getId());
        result.put("actorName", actor.getName());
        result.put("magicLink", ACTOR_POST_URL + link.getToken());
        result.put("expiresAt", link.getExpiresAt());
        result.put("singleUse", true);
        return ResponseEntity.ok(ApiResponse.ok(result, "Magic link created. Send it only to the actor's verified contact."));
    }

    /**
     * Approve one submitted trivia fact (IMDb item 1). Only approved
     * facts appear on the movie page.
     */
    @PostMapping("/trivia/{id}/approve")
    @Operation(summary = "Approve a trivia fact (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveTrivia(
            @PathVariable Long id,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        try {
            MovieTrivia trivia = extrasService.approveTrivia(id);
            Map<String, Object> result = new HashMap<>();
            result.put("id", trivia.getId());
            result.put("movieId", trivia.getMovie().getId());
            result.put("fact", trivia.getFact());
            result.put("approved", true);
            return ResponseEntity.ok(ApiResponse.ok(result, "Trivia approved."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
    }

    /**
     * Approve one submitted quote (IMDb item 2). Only approved quotes
     * appear on the movie page.
     */
    @PostMapping("/quotes/{id}/approve")
    @Operation(summary = "Approve a quote (ADMIN only)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> approveQuote(
            @PathVariable Long id,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        try {
            MovieQuote quote = extrasService.approveQuote(id);
            Map<String, Object> result = new HashMap<>();
            result.put("id", quote.getId());
            result.put("movieId", quote.getMovie().getId());
            result.put("quote", quote.getQuote());
            result.put("character", quote.getCharacter());
            result.put("approved", true);
            return ResponseEntity.ok(ApiResponse.ok(result, "Quote approved."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        }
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
