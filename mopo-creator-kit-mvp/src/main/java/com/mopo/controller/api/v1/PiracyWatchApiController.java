package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.LeakFinding;
import com.mopo.entity.LeakFindingStatus;
import com.mopo.entity.MonitoredSource;
import com.mopo.entity.PiracyAlert;
import com.mopo.entity.User;
import com.mopo.entity.WatchedFilm;
import com.mopo.repository.UserRepository;
import com.mopo.service.PiracyWatchService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * PiracyWatch v1 — register films to watch, list findings, review them,
 * trigger a manual re-check, and report leaks by hand.
 *
 * <p>All data is scoped to the authenticated B2B user (the film owner);
 * a film or finding belonging to someone else reads as "not found".
 * Responses use {@link ApiResponse} and plain DTO maps — entities are never
 * serialised directly, so no owner / credential fields can leak.</p>
 */
@RestController
@RequestMapping("/api/v1/piracy-watch")
@Tag(name = "Piracy Watch", description = "Per-film piracy monitoring: register a film, scan the web, review findings")
public class PiracyWatchApiController {

    private static final Logger log = LoggerFactory.getLogger(PiracyWatchApiController.class);

    private final PiracyWatchService watchService;
    private final UserRepository userRepository;

    public PiracyWatchApiController(PiracyWatchService watchService, UserRepository userRepository) {
        this.watchService = watchService;
        this.userRepository = userRepository;
    }

    // ===== FILMS =====

    @PostMapping("/films")
    @Operation(summary = "Register a film to watch for leaks")
    public ResponseEntity<ApiResponse<Map<String, Object>>> registerFilm(
            @RequestBody RegisterFilmBody body, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            WatchedFilm film = watchService.registerFilm(user, new PiracyWatchService.RegisterFilmRequest(
                    body.title(), body.alternateTitles(), body.language(), body.releaseDate(),
                    body.runtimeMinutes(), body.tmdbId(), body.imdbId()));
            return ResponseEntity.ok(ApiResponse.ok(filmDto(film), "Film registered for piracy monitoring"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    @GetMapping("/films")
    @Operation(summary = "List the films the current user is watching")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFilms(Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        List<Map<String, Object>> films = watchService.listFilms(user).stream()
                .map(PiracyWatchApiController::filmDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(films));
    }

    @GetMapping("/films/{filmId}")
    @Operation(summary = "Film summary: finding counts, last check, SerpAPI status")
    public ResponseEntity<ApiResponse<Map<String, Object>>> filmSummary(
            @PathVariable Long filmId, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            return ResponseEntity.ok(ApiResponse.ok(watchService.filmSummary(user, filmId)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        }
    }

    // ===== FINDINGS =====

    @GetMapping("/films/{filmId}/findings")
    @Operation(summary = "List leak findings for a film, newest first")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listFindings(
            @PathVariable Long filmId, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            List<Map<String, Object>> findings = watchService.listFindings(user, filmId).stream()
                    .map(PiracyWatchApiController::findingDto)
                    .toList();
            return ResponseEntity.ok(ApiResponse.ok(findings));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/findings/{findingId}/status")
    @Operation(summary = "Mark a finding CONFIRMED, FALSE_POSITIVE or REMOVED")
    public ResponseEntity<ApiResponse<Map<String, Object>>> markFinding(
            @PathVariable Long findingId, @RequestBody MarkFindingBody body, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        LeakFindingStatus status;
        try {
            status = LeakFindingStatus.valueOf(body.status());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    "Status must be one of NEW, CONFIRMED, FALSE_POSITIVE, REMOVED"));
        }
        try {
            LeakFinding finding = watchService.markFinding(user, findingId, status);
            return ResponseEntity.ok(ApiResponse.ok(findingDto(finding), "Finding marked " + status));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/films/{filmId}/manual-finding")
    @Operation(summary = "Report a leak by hand (URL seen in a channel, forwarded link, …)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> manualFinding(
            @PathVariable Long filmId, @RequestBody ManualFindingBody body, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            LeakFinding finding = watchService.recordManualFinding(user, filmId,
                    new PiracyWatchService.ManualFindingRequest(
                            body.sourceUrl(), body.title(), body.snippet(), body.confidence()));
            return ResponseEntity.ok(ApiResponse.ok(findingDto(finding), "Leak report recorded"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    // ===== RE-CHECK =====

    @PostMapping("/films/{filmId}/recheck")
    @Operation(summary = "Trigger a manual web re-check for a film (rate-limited per film)")
    public ResponseEntity<ApiResponse<Map<String, Object>>> recheck(
            @PathVariable Long filmId, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            PiracyWatchService.RecheckResult result = watchService.recheckFilm(user, filmId);
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("filmId", result.filmId());
            data.put("checkedAt", result.checkedAt());
            data.put("webResultsSeen", result.webResultsSeen());
            data.put("findingsCreated", result.findingsCreated());
            data.put("alertsRaised", result.alertsRaised());
            data.put("telegramNotes", result.telegramNotes());
            data.put("serpApiConfigured", result.serpApiConfigured());
            if (!result.serpApiConfigured()) {
                data.put("warning", "SerpAPI is not configured, so the web search returned no results. "
                        + "Set SERPAPI_API_KEY and SERPAPI_ENABLED=true to enable live web monitoring.");
            }
            return ResponseEntity.ok(ApiResponse.ok(data, "Re-check complete"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        } catch (IllegalStateException e) {
            // Rate-limited re-check (or monitoring disabled for the film).
            return ResponseEntity.status(HttpStatus.TOO_MANY_REQUESTS).body(ApiResponse.error(e.getMessage()));
        }
    }

    // ===== MONITORED SOURCES =====

    @GetMapping("/films/{filmId}/sources")
    @Operation(summary = "List monitored sources for a film (web search, Telegram channels)")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listSources(
            @PathVariable Long filmId, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        try {
            List<Map<String, Object>> sources = watchService.listSources(user, filmId).stream()
                    .map(PiracyWatchApiController::sourceDto)
                    .toList();
            return ResponseEntity.ok(ApiResponse.ok(sources));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND).body(ApiResponse.error(e.getMessage()));
        }
    }

    @PostMapping("/films/{filmId}/sources")
    @Operation(summary = "Add a monitored source — a public t.me channel URL for Telegram")
    public ResponseEntity<ApiResponse<Map<String, Object>>> addSource(
            @PathVariable Long filmId, @RequestBody AddSourceBody body, Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        MonitoredSource.SourceType type;
        try {
            type = MonitoredSource.SourceType.valueOf(body.sourceType());
        } catch (Exception e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(
                    "sourceType must be WEB_SEARCH or TELEGRAM_CHANNEL"));
        }
        try {
            MonitoredSource source = watchService.addMonitoredSource(user, filmId, type, body.identifier());
            return ResponseEntity.ok(ApiResponse.ok(sourceDto(source), "Source added"));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        }
    }

    // ===== ALERTS =====

    @GetMapping("/alerts")
    @Operation(summary = "List the high-confidence leak alerts raised for the current user")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listAlerts(Authentication authentication) {
        User user = requireUser(authentication);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(ApiResponse.error("User not found"));
        }
        List<Map<String, Object>> alerts = watchService.listAlerts(user).stream()
                .map(PiracyWatchApiController::alertDto)
                .toList();
        return ResponseEntity.ok(ApiResponse.ok(alerts));
    }

    // ===== Helpers =====

    private User requireUser(Authentication authentication) {
        if (authentication == null) {
            return null;
        }
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private static Map<String, Object> filmDto(WatchedFilm film) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", film.getId());
        dto.put("title", film.getTitle());
        dto.put("alternateTitles", film.getAlternateTitles());
        dto.put("language", film.getLanguage());
        dto.put("releaseDate", film.getReleaseDate());
        dto.put("runtimeMinutes", film.getRuntimeMinutes());
        dto.put("tmdbId", film.getTmdbId());
        dto.put("imdbId", film.getImdbId());
        dto.put("active", film.isActive());
        dto.put("lastCheckedAt", film.getLastCheckedAt());
        dto.put("createdAt", film.getCreatedAt());
        return dto;
    }

    private static Map<String, Object> findingDto(LeakFinding finding) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", finding.getId());
        dto.put("filmId", finding.getFilm().getId());
        dto.put("filmTitle", finding.getFilm().getTitle());
        dto.put("source", finding.getSource().name());
        dto.put("sourceUrl", finding.getSourceUrl());
        dto.put("sourceName", finding.getSourceName());
        dto.put("title", finding.getTitle());
        dto.put("snippet", finding.getSnippet());
        dto.put("confidence", finding.getConfidence());
        dto.put("status", finding.getStatus().name());
        dto.put("detectedAt", finding.getDetectedAt());
        dto.put("reviewedAt", finding.getReviewedAt());
        return dto;
    }

    private static Map<String, Object> sourceDto(MonitoredSource source) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", source.getId());
        dto.put("filmId", source.getFilm().getId());
        dto.put("sourceType", source.getSourceType().name());
        dto.put("identifier", source.getIdentifier());
        dto.put("enabled", source.isEnabled());
        dto.put("lastCheckedAt", source.getLastCheckedAt());
        dto.put("createdAt", source.getCreatedAt());
        return dto;
    }

    private static Map<String, Object> alertDto(PiracyAlert alert) {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("id", alert.getId());
        dto.put("findingId", alert.getFinding().getId());
        dto.put("filmTitle", alert.getFinding().getFilm().getTitle());
        dto.put("sourceUrl", alert.getFinding().getSourceUrl());
        dto.put("channel", alert.getChannel());
        dto.put("message", alert.getMessage());
        dto.put("sentAt", alert.getSentAt());
        return dto;
    }

    public record RegisterFilmBody(
            String title,
            List<String> alternateTitles,
            String language,
            LocalDate releaseDate,
            Integer runtimeMinutes,
            Integer tmdbId,
            String imdbId) {
    }

    public record MarkFindingBody(String status) {
    }

    public record ManualFindingBody(String sourceUrl, String title, String snippet, Double confidence) {
    }

    public record AddSourceBody(String sourceType, String identifier) {
    }
}
