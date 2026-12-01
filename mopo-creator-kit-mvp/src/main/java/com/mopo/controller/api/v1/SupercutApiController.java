package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.SupercutDto;
import com.mopo.entity.ClipSuggestion;
import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.SmartSupercutService;
import com.mopo.service.SupercutService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/supercuts")
@Tag(name = "Supercuts", description = "Video supercut creation and publishing")
public class SupercutApiController {

    private final SupercutService supercutService;
    private final SmartSupercutService smartSupercutService;
    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;

    public SupercutApiController(SupercutService supercutService,
                                 SmartSupercutService smartSupercutService,
                                 PromotionRepository promotionRepository,
                                 UserRepository userRepository) {
        this.supercutService = supercutService;
        this.smartSupercutService = smartSupercutService;
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Operation(summary = "List all supercuts")
    public ResponseEntity<ApiResponse<List<SupercutDto>>> listSupercuts() {
        try {
            List<SupercutDto> supercuts = supercutService.findAll().stream()
                    .map(SupercutDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(supercuts));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list supercuts: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get supercut detail")
    public ResponseEntity<ApiResponse<SupercutDto>> getSupercutDetail(@PathVariable Long id) {
        try {
            Optional<Supercut> supercutOpt = supercutService.findById(id);
            if (supercutOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(ApiResponse.ok(SupercutDto.from(supercutOpt.get())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get supercut: " + e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a new supercut")
    public ResponseEntity<ApiResponse<SupercutDto>> createSupercut(
            @RequestParam String title,
            @RequestParam String videoUrl,
            @RequestParam Integer startTime,
            @RequestParam Integer endTime,
            @RequestParam(required = false) Long promotionId) {
        try {
            if (startTime >= endTime) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Start time must be less than end time"));
            }

            int duration = endTime - startTime;
            if (duration < 3 || duration > 90) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Supercut duration must be between 3-90 seconds for Instagram Reels"));
            }

            Promotion promotion = null;
            if (promotionId != null) {
                promotion = promotionRepository.findById(promotionId).orElse(null);
            }

            Supercut supercut = supercutService.createSupercut(title, videoUrl, startTime, endTime, promotion);
            Supercut processed = supercutService.processSupercut(supercut.getId());

            return ResponseEntity.ok(ApiResponse.ok(SupercutDto.from(processed), "Supercut created and processed."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to create supercut: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/publish")
    @Operation(summary = "Publish supercut to Instagram")
    public ResponseEntity<ApiResponse<SupercutDto>> publishToInstagram(
            @PathVariable Long id,
            @RequestParam(required = false, defaultValue = "") String caption,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }

            Supercut supercut = supercutService.publishToInstagram(id, user, caption);
            return ResponseEntity.ok(ApiResponse.ok(SupercutDto.from(supercut), "Published to Instagram successfully."));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to publish to Instagram: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a supercut")
    public ResponseEntity<ApiResponse<Void>> deleteSupercut(@PathVariable Long id) {
        try {
            supercutService.deleteSupercut(id);
            return ResponseEntity.ok(ApiResponse.ok(null, "Supercut deleted successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to delete supercut: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/reprocess")
    @Operation(summary = "Reprocess a supercut video")
    public ResponseEntity<ApiResponse<SupercutDto>> reprocessSupercut(@PathVariable Long id) {
        try {
            Supercut supercut = supercutService.processSupercut(id);
            return ResponseEntity.ok(ApiResponse.ok(SupercutDto.from(supercut), "Supercut reprocessed."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to reprocess supercut: " + e.getMessage()));
        }
    }

    @PostMapping("/analyze")
    @Operation(summary = "AI-powered video analysis for clip suggestions")
    public ResponseEntity<ApiResponse<List<ClipSuggestion>>> analyzeVideo(
            @RequestParam String videoUrl,
            @RequestParam(required = false) Long promotionId,
            Authentication authentication) {
        try {
            // Metered per user: the cap is enforced inside the service before
            // any provider call is spent, so a capped user gets 429 here.
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }
            List<ClipSuggestion> suggestions = smartSupercutService.analyzeAndSuggest(videoUrl, promotionId, user);
            return ResponseEntity.ok(ApiResponse.ok(suggestions));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            // Metering cap (429) — must propagate, not become a 500.
            throw e;
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Video analysis failed: " + e.getMessage()));
        }
    }
}
