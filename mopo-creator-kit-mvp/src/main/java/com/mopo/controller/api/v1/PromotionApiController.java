package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.PromotionDto;
import com.mopo.entity.Movie;
import com.mopo.entity.Promotion;
import com.mopo.entity.PromotionType;
import com.mopo.entity.User;
import com.mopo.repository.MovieRepository;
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
    private final MovieRepository movieRepository;

    public PromotionApiController(PromotionRepository promotionRepository,
                                  UserRepository userRepository,
                                  MovieRepository movieRepository) {
        this.promotionRepository = promotionRepository;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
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
    @Operation(summary = "List the newest published public promotions (no login required)")
    public ResponseEntity<ApiResponse<List<PromotionDto>>> listPublicPromotions(
            @RequestParam(required = false) Long movieId,
            @RequestParam(required = false) String type) {
        try {
            List<Promotion> promotions;
            if (movieId != null) {
                // P3: promotions tied to one movie — the movie page's feed.
                promotions = promotionRepository.findTop20ByPublishedTrueAndMovieIdOrderByIdDesc(movieId);
            } else if (type != null && !type.isBlank()) {
                PromotionType promotionType;
                try {
                    promotionType = PromotionType.valueOf(type.trim().toUpperCase());
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest().body(ApiResponse.error("Unknown promotion type: " + type));
                }
                promotions = promotionRepository.findTop20ByPublishedTrueAndTypeOrderByIdDesc(promotionType);
            } else {
                // P3: drafts (published=false) never appear on the public feed.
                promotions = promotionRepository.findTop20ByPublishedTrueOrderByIdDesc();
            }
            List<PromotionDto> dtos = promotions.stream()
                    .map(PromotionDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(dtos));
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
            applyP3Fields(promotion, form);
            Promotion saved = promotionRepository.save(promotion);
            return ResponseEntity.ok(ApiResponse.ok(PromotionDto.from(saved), "Promotion created successfully."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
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
            // CO-11: partial-update semantics — only the fields present in
            // the form are changed. The old code required title AND
            // description on every PUT and overwrote imageUrl/videoUrl with
            // null when they were omitted, so a partial update (e.g. just
            // toggling published) failed or wiped fields.
            if (form == null || (form.getTitle() == null && form.getDescription() == null
                    && form.getImageUrl() == null && form.getVideoUrl() == null
                    && form.getMovieId() == null && form.getType() == null
                    && form.getPublished() == null)) {
                return ResponseEntity.badRequest().body(ApiResponse.error("nothing to update"));
            }
            if (form.getTitle() != null && form.getTitle().isBlank()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("title must not be blank"));
            }

            Promotion promotion = promotionOpt.get();
            if (form.getTitle() != null) {
                promotion.setTitle(form.getTitle());
            }
            if (form.getDescription() != null) {
                promotion.setDescription(form.getDescription());
            }
            if (form.getImageUrl() != null) {
                promotion.setImageUrl(form.getImageUrl());
            }
            if (form.getVideoUrl() != null) {
                promotion.setVideoUrl(form.getVideoUrl());
            }
            applyP3Fields(promotion, form);
            Promotion updated = promotionRepository.save(promotion);

            return ResponseEntity.ok(ApiResponse.ok(PromotionDto.from(updated), "Promotion updated successfully."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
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
     * P3: applies the movie link, type, and publish flag from the form.
     * Unknown movieId / type is a 400 (thrown as IllegalArgumentException
     * and mapped by the caller's catch). On update, absent fields leave
     * the stored values alone; sending published=false un-publishes.
     */
    private void applyP3Fields(Promotion promotion, PromotionForm form) {
        if (form.getMovieId() != null) {
            Movie movie = movieRepository.findById(form.getMovieId())
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Movie not found: " + form.getMovieId()));
            promotion.setMovie(movie);
        }
        if (form.getType() != null && !form.getType().isBlank()) {
            try {
                promotion.setType(PromotionType.valueOf(form.getType().trim().toUpperCase()));
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Unknown promotion type: " + form.getType());
            }
        }
        if (form.getPublished() != null) {
            promotion.setPublished(form.getPublished());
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
        /** P3: movie this promotion is tied to (optional). */
        private Long movieId;
        /** P3: PromotionType name (optional). */
        private String type;
        /** P3: publish flag — drafts stay off the public feed. */
        private Boolean published;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getImageUrl() { return imageUrl; }
        public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
        public String getVideoUrl() { return videoUrl; }
        public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }
        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getType() { return type; }
        public void setType(String type) { this.type = type; }
        public Boolean getPublished() { return published; }
        public void setPublished(Boolean published) { this.published = published; }
    }
}
