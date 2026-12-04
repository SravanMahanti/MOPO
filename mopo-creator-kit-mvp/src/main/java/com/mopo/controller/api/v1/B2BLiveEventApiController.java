package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.LiveEventDto;
import com.mopo.entity.*;
import com.mopo.repository.LiveEventRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/b2b/live-events")
@Tag(name = "B2B Live Events", description = "Live-event management for studios (B2B_USER)")
public class B2BLiveEventApiController {

    private final LiveEventRepository liveEventRepository;
    private final MovieRepository movieRepository;
    private final UserRepository userRepository;

    public B2BLiveEventApiController(LiveEventRepository liveEventRepository,
                                     MovieRepository movieRepository,
                                     UserRepository userRepository) {
        this.liveEventRepository = liveEventRepository;
        this.movieRepository = movieRepository;
        this.userRepository = userRepository;
    }

    private boolean isB2bOrAdmin(User user) {
        return user.getRole() == UserRole.B2B_USER || user.getRole() == UserRole.ADMIN;
    }

    private User requireB2bUser(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    @GetMapping
    @Operation(summary = "List live events created by the current studio")
    public ResponseEntity<ApiResponse<List<LiveEventDto>>> listMine(Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            List<LiveEventDto> dtos = liveEventRepository.findByCreatedByIdOrderByScheduledAtDesc(user.getId())
                    .stream().map(LiveEventDto::from).collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list live events: " + e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a live event")
    public ResponseEntity<ApiResponse<LiveEventDto>> createLiveEvent(
            @RequestBody LiveEventForm form,
            Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            if (form == null || form.getTitle() == null || form.getTitle().isBlank()
                    || form.getKind() == null || form.getKind().isBlank()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("title and kind are required"));
            }
            LiveEvent event = new LiveEvent();
            applyForm(event, form);
            event.setCreatedBy(user);
            LiveEvent saved = liveEventRepository.save(event);
            return ResponseEntity.ok(ApiResponse.ok(LiveEventDto.from(saved), "Live event created."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to create live event: " + e.getMessage()));
        }
    }

    @PutMapping("/{id}")
    @Operation(summary = "Update a live event (incl. marking ended + setting replayUrl)")
    public ResponseEntity<ApiResponse<LiveEventDto>> updateLiveEvent(
            @PathVariable Long id,
            @RequestBody LiveEventForm form,
            Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            Optional<LiveEvent> eventOpt = liveEventRepository.findById(id);
            if (eventOpt.isEmpty() || !ownsOrAdmin(eventOpt.get(), user)) {
                return ResponseEntity.notFound().build();
            }
            LiveEvent event = eventOpt.get();
            applyForm(event, form);
            LiveEvent saved = liveEventRepository.save(event);
            return ResponseEntity.ok(ApiResponse.ok(LiveEventDto.from(saved), "Live event updated."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to update live event: " + e.getMessage()));
        }
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a live event")
    public ResponseEntity<ApiResponse<Void>> deleteLiveEvent(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = requireB2bUser(authentication);
            if (user == null || !isB2bOrAdmin(user)) {
                return ResponseEntity.status(403).body(ApiResponse.error("B2B access required"));
            }
            Optional<LiveEvent> eventOpt = liveEventRepository.findById(id);
            if (eventOpt.isEmpty() || !ownsOrAdmin(eventOpt.get(), user)) {
                return ResponseEntity.notFound().build();
            }
            liveEventRepository.delete(eventOpt.get());
            return ResponseEntity.ok(ApiResponse.ok(null, "Live event deleted."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to delete live event: " + e.getMessage()));
        }
    }

    private boolean ownsOrAdmin(LiveEvent event, User user) {
        if (user.getRole() == UserRole.ADMIN) {
            return true;
        }
        return event.getCreatedBy() != null && event.getCreatedBy().getId().equals(user.getId());
    }

    private void applyForm(LiveEvent event, LiveEventForm form) {
        if (form.getTitle() != null) {
            event.setTitle(form.getTitle());
        }
        if (form.getKind() != null && !form.getKind().isBlank()) {
            event.setKind(LiveEventKind.valueOf(form.getKind()));
        }
        if (form.getPlatform() != null && !form.getPlatform().isBlank()) {
            event.setPlatform(LiveEventPlatform.valueOf(form.getPlatform()));
        }
        if (form.getUrl() != null) {
            event.setUrl(form.getUrl());
        }
        if (form.getVenue() != null) {
            event.setVenue(form.getVenue());
        }
        if (form.getScheduledAt() != null && !form.getScheduledAt().isBlank()) {
            try {
                event.setScheduledAt(LocalDateTime.parse(form.getScheduledAt()));
            } catch (DateTimeParseException e) {
                throw new IllegalArgumentException("scheduledAt must be ISO-8601, e.g. 2026-12-10T18:00:00");
            }
        }
        if (form.getStatus() != null && !form.getStatus().isBlank()) {
            event.setStatus(LiveEventStatus.valueOf(form.getStatus()));
        }
        if (form.getReplayUrl() != null) {
            event.setReplayUrl(form.getReplayUrl());
        }
        if (form.getMovieId() != null) {
            movieRepository.findById(form.getMovieId()).ifPresent(event::setMovie);
        }
    }

    public static class LiveEventForm {
        private Long movieId;
        private String title;
        private String kind;
        private String platform;
        private String url;
        private String venue;
        private String scheduledAt;
        private String status;
        private String replayUrl;

        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getKind() { return kind; }
        public void setKind(String kind) { this.kind = kind; }
        public String getPlatform() { return platform; }
        public void setPlatform(String platform) { this.platform = platform; }
        public String getUrl() { return url; }
        public void setUrl(String url) { this.url = url; }
        public String getVenue() { return venue; }
        public void setVenue(String venue) { this.venue = venue; }
        public String getScheduledAt() { return scheduledAt; }
        public void setScheduledAt(String scheduledAt) { this.scheduledAt = scheduledAt; }
        public String getStatus() { return status; }
        public void setStatus(String status) { this.status = status; }
        public String getReplayUrl() { return replayUrl; }
        public void setReplayUrl(String replayUrl) { this.replayUrl = replayUrl; }
    }
}
