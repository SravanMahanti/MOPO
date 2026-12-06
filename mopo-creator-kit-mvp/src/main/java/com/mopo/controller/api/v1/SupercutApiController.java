package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.SupercutDto;
import com.mopo.entity.ClipSuggestion;
import com.mopo.entity.Promotion;
import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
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
            @RequestBody CreateSupercutRequest request) {
        try {
            if (request == null || request.getTitle() == null || request.getTitle().isBlank()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("title is required"));
            }
            String videoUrl = request.getSourceVideoUrl();
            Integer startTime = request.getStartTimeSeconds();
            Integer endTime = request.getEndTimeSeconds();
            // N4: name the missing field(s) instead of one blanket message —
            // the rendered test got this 400 with a filled form, and the
            // blanket text made it impossible to tell which field the
            // backend actually received as null. The contract itself is
            // proven by SupercutCreateContractTest (both the current and
            // legacy field names bind); if this fires live again, the
            // field list shows exactly what the proxy/browser dropped.
            java.util.List<String> missing = new java.util.ArrayList<>();
            if (videoUrl == null || videoUrl.isBlank()) missing.add("sourceVideoUrl");
            if (startTime == null) missing.add("startTimeSeconds");
            if (endTime == null) missing.add("endTimeSeconds");
            if (!missing.isEmpty()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Missing required field(s): " + String.join(", ", missing)));
            }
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
            if (request.getPromotionId() != null) {
                promotion = promotionRepository.findById(request.getPromotionId()).orElse(null);
            }

            Supercut supercut = supercutService.createSupercut(request.getTitle(), videoUrl, startTime, endTime, promotion);
            Supercut processed = supercutService.processSupercut(supercut.getId());

            // CO-10 root cause: the message claimed success even when
            // processing FAILED (e.g. yt-dlp missing, so YouTube clips can
            // never process). Report the actual outcome so API callers and
            // the frontend don't have to second-guess the message.
            String message = processed.getStatus() == SupercutStatus.FAILED
                    ? "Supercut created, but processing failed"
                            + (processed.getErrorMessage() != null
                                    ? ": " + processed.getErrorMessage() : ".")
                    : "Supercut created and processed.";
            return ResponseEntity.ok(ApiResponse.ok(SupercutDto.from(processed), message));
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
        } catch (IllegalArgumentException e) {
            // BR-6: missing supercut is a 404, not a 500.
            return ResponseEntity.status(404)
                    .body(ApiResponse.error("Supercut not found: " + id));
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

    @GetMapping("/{id}/video")
    @Operation(summary = "Stream a supercut's processed MP4 (local renders are filesystem paths, not URLs)")
    public ResponseEntity<org.springframework.core.io.Resource> streamProcessedVideo(@PathVariable Long id) {
        org.springframework.core.io.Resource resource = supercutService.getProcessedVideoResource(id)
                .orElseThrow(() -> new org.springframework.web.server.ResponseStatusException(
                        org.springframework.http.HttpStatus.NOT_FOUND));
        return ResponseEntity.ok()
                .contentType(org.springframework.http.MediaType.parseMediaType("video/mp4"))
                .header(org.springframework.http.HttpHeaders.CONTENT_DISPOSITION,
                        "inline; filename=\"supercut-" + id + ".mp4\"")
                .body(resource);
    }

    @PostMapping("/analyze")
    @Operation(summary = "AI-powered video analysis for clip suggestions")
    public ResponseEntity<ApiResponse<List<ClipSuggestion>>> analyzeVideo(
            @RequestBody AnalyzeRequest request,
            Authentication authentication) {
        try {
            // Metered per user: the cap is enforced inside the service before
            // any provider call is spent, so a capped user gets 429 here.
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }
            if (request == null || request.getVideoUrl() == null || request.getVideoUrl().isBlank()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("videoUrl is required"));
            }
            List<ClipSuggestion> suggestions = smartSupercutService.analyzeAndSuggest(
                    request.getVideoUrl(), request.getPromotionId(), user);
            return ResponseEntity.ok(ApiResponse.ok(suggestions));
        } catch (org.springframework.web.server.ResponseStatusException e) {
            // Metering cap (429) — must propagate, not become a 500.
            throw e;
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Video analysis failed: " + e.getMessage()));
        }
    }

    /**
     * JSON body for POST /api/v1/supercuts (Phase 2, WS3). Field names match
     * what the Next.js create page sends (sourceVideoUrl / startTimeSeconds /
     * endTimeSeconds); the old @RequestParam names (videoUrl / startTime /
     * endTime) are accepted as aliases so older callers keep working.
     */
    public static class CreateSupercutRequest {
        private String title;
        @com.fasterxml.jackson.annotation.JsonAlias("videoUrl")
        private String sourceVideoUrl;
        @com.fasterxml.jackson.annotation.JsonAlias("startTime")
        private Integer startTimeSeconds;
        @com.fasterxml.jackson.annotation.JsonAlias("endTime")
        private Integer endTimeSeconds;
        private Long promotionId;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getSourceVideoUrl() { return sourceVideoUrl; }
        public void setSourceVideoUrl(String sourceVideoUrl) { this.sourceVideoUrl = sourceVideoUrl; }
        public Integer getStartTimeSeconds() { return startTimeSeconds; }
        public void setStartTimeSeconds(Integer startTimeSeconds) { this.startTimeSeconds = startTimeSeconds; }
        public Integer getEndTimeSeconds() { return endTimeSeconds; }
        public void setEndTimeSeconds(Integer endTimeSeconds) { this.endTimeSeconds = endTimeSeconds; }
        public Long getPromotionId() { return promotionId; }
        public void setPromotionId(Long promotionId) { this.promotionId = promotionId; }
    }

    /** JSON body for POST /api/v1/supercuts/analyze (Phase 2, WS3). */
    public static class AnalyzeRequest {
        private String videoUrl;
        private Long promotionId;

        public String getVideoUrl() { return videoUrl; }
        public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }
        public Long getPromotionId() { return promotionId; }
        public void setPromotionId(Long promotionId) { this.promotionId = promotionId; }
    }
}
