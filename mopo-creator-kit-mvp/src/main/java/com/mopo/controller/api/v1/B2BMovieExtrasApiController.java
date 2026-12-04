package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieExtrasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * IMDb item 3 — studio side: set the box office & awards strip for a
 * movie. Figures are always stored as producer-reported (source
 * PRODUCER) so they never pass as TMDB fact.
 */
@RestController
@RequestMapping("/api/v1/b2b/movies/{movieId}/box-office")
@Tag(name = "Box office (B2B)", description = "Set box office and awards for a movie")
public class B2BMovieExtrasApiController {

    private final MovieExtrasService extrasService;
    private final UserRepository userRepository;

    public B2BMovieExtrasApiController(MovieExtrasService extrasService,
                                       UserRepository userRepository) {
        this.extrasService = extrasService;
        this.userRepository = userRepository;
    }

    @PutMapping
    @Operation(summary = "Set box office & awards for a movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> setBoxOffice(
            @PathVariable Long movieId,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            if (user.getRole() != UserRole.B2B_USER && user.getRole() != UserRole.ADMIN) {
                return ResponseEntity.status(403).body(ApiResponse.error("Studio access required"));
            }
            Map<String, Object> data = extrasService.setBoxOffice(movieId, body != null ? body : Map.of());
            return ResponseEntity.ok(ApiResponse.ok(data, "Box office updated."));
        } catch (IllegalArgumentException e) {
            if ("Movie not found".equals(e.getMessage())) {
                return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
            }
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (IllegalStateException e) {
            return ResponseEntity.status(401).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to set box office: " + e.getMessage()));
        }
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
