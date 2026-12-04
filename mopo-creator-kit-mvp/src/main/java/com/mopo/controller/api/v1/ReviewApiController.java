package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieExtrasService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * IMDb item 5 (small core): helpful votes on movie reviews. One vote per
 * user per review.
 */
@RestController
@RequestMapping("/api/v1/reviews")
@Tag(name = "Reviews", description = "Helpful votes on movie reviews")
public class ReviewApiController {

    private final MovieExtrasService extrasService;
    private final UserRepository userRepository;

    public ReviewApiController(MovieExtrasService extrasService,
                               UserRepository userRepository) {
        this.extrasService = extrasService;
        this.userRepository = userRepository;
    }

    @PostMapping("/{id}/helpful")
    @Operation(summary = "Mark a review helpful (one vote per user)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markHelpful(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            long helpfulCount = extrasService.markReviewHelpful(id, user);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("reviewId", id);
            data.put("helpfulCount", helpfulCount);
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to mark review helpful: " + e.getMessage()));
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
