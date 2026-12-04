package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.LiveEventDto;
import com.mopo.entity.LiveEvent;
import com.mopo.entity.LiveEventStatus;
import com.mopo.repository.LiveEventRepository;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/live-events")
@Tag(name = "Live Events", description = "Public live-event announcements (streams, in-person events, premieres)")
public class LiveEventApiController {

    private final LiveEventRepository liveEventRepository;

    public LiveEventApiController(LiveEventRepository liveEventRepository) {
        this.liveEventRepository = liveEventRepository;
    }

    @GetMapping
    @Operation(summary = "List upcoming + live events, soonest first (no login required)")
    public ResponseEntity<ApiResponse<List<LiveEventDto>>> listLiveEvents(
            @RequestParam(required = false) Long movieId) {
        try {
            List<LiveEvent> events;
            List<LiveEventStatus> visible = List.of(LiveEventStatus.SCHEDULED, LiveEventStatus.LIVE);
            if (movieId != null) {
                events = liveEventRepository.findByMovieIdAndStatusInOrderByScheduledAtAsc(movieId, visible);
            } else {
                events = liveEventRepository.findByStatusInOrderByScheduledAtAsc(visible);
            }
            List<LiveEventDto> dtos = events.stream()
                    .map(LiveEventDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list live events: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get one live event (no login required)")
    public ResponseEntity<ApiResponse<LiveEventDto>> getLiveEvent(@PathVariable Long id) {
        try {
            return liveEventRepository.findById(id)
                    .map(e -> ResponseEntity.ok(ApiResponse.ok(LiveEventDto.from(e))))
                    .orElseGet(() -> ResponseEntity.notFound().build());
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get live event: " + e.getMessage()));
        }
    }
}
