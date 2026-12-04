package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.PromotionDto;
import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/promotions")
@Tag(name = "Promotions", description = "Promotion management for B2B users")
public class PromotionApiController {

    private final PromotionRepository promotionRepository;
    private final UserRepository userRepository;

    public PromotionApiController(PromotionRepository promotionRepository,
                                  UserRepository userRepository) {
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
    }

    @GetMapping
    @Operation(summary = "List promotions for the current user")
    public ResponseEntity<ApiResponse<List<PromotionDto>>> listPromotions(Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            List<PromotionDto> promotions = promotionRepository.findByOwnerId(user.getId()).stream()
                    .map(PromotionDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(promotions));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list promotions: " + e.getMessage()));
        }
    }

    @GetMapping("/public")
    @Operation(summary = "List the newest public promotions (no login required)")
    public ResponseEntity<ApiResponse<List<PromotionDto>>> listPublicPromotions() {
        try {
            List<PromotionDto> promotions = promotionRepository.findTop20ByOrderByIdDesc().stream()
                    .map(PromotionDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(promotions));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list public promotions: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get promotion detail")
    public ResponseEntity<ApiResponse<PromotionDto>> getPromotion(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Promotion> promotionOpt = promotionRepository.findByIdAndOwnerId(id, user.getId());
            if (promotionOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(ApiResponse.ok(PromotionDto.from(promotionOpt.get())));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get promotion: " + e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a new promotion")
    public ResponseEntity<ApiResponse<PromotionDto>> createPromotion(
            @RequestBody PromotionForm form,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            if (form == null || form.getTitle() == null || form.getTitle().isBlank()
                    || form.getDescription() == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("title and description are required"));
            }
            Promotion promotion = new Promotion(form.getTitle(), form.getDescription(),
                    form.getImageUrl(), form.getVideoUrl());
            promotion.setOwner(user);
            Promotion saved = promotionRepository.save(promotion);
            return ResponseEntity.ok(ApiResponse.ok(PromotionDto.from(saved), "Promotion created successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to create promotion: " + e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update an existing promotion")
    public ResponseEntity<ApiResponse<PromotionDto>> updatePromotion(
            @PathVariable Long id,
            @RequestBody PromotionForm form,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Promotion> promotionOpt = promotionRepository.findByIdAndOwnerId(id, user.getId());
            if (promotionOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }
            if (form == null || form.getTitle() == null || form.getTitle().isBlank()
                    || form.getDescription() == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("title and description are required"));
            }

            Promotion promotion = promotionOpt.get();
            promotion.setTitle(form.getTitle());
            promotion.setDescription(form.getDescription());
            promotion.setImageUrl(form.getImageUrl());
            promotion.setVideoUrl(form.getVideoUrl());
            Promotion updated = promotionRepository.save(promotion);

            return ResponseEntity.ok(ApiResponse.ok(PromotionDto.from(updated), "Promotion updated successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to update promotion: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a promotion")
    public ResponseEntity<ApiResponse<Void>> deletePromotion(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Promotion> promotionOpt = promotionRepository.findByIdAndOwnerId(id, user.getId());
            if (promotionOpt.isEmpty()) {
                return ResponseEntity.notFound().build();
            }

            promotionRepository.delete(promotionOpt.get());
            return ResponseEntity.ok(ApiResponse.ok(null, "Promotion deleted successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to delete promotion: " + e.getMessage()));
        }
    }

    /**
     * JSON body for POST / PUT /api/v1/promotions (Phase 2, WS3). Field
     * names match the Next.js promotions form; the old @RequestParam
     * contract returned 400 for every JSON call from the page.
     */
    public static class PromotionForm {
        private String title;
        private String description;
        private String imageUrl;
        private String videoUrl;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getImageUrl() { return imageUrl; }
        public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
        public String getVideoUrl() { return videoUrl; }
        public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }
    }
}
