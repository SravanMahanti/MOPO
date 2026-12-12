package com.mopo.controller.api.v1;

import com.mopo.dto.WikidataFilm;
import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.WikidataCatalogImportService;
import com.mopo.service.WikidataImportJobService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Optional;

/**
 * Admin trigger for the Wikidata (CC0) context-tier catalog import.
 * Mirrors {@link AdminApiController}'s in-controller ADMIN check.
 * Defaults to dry-run: pass {@code ?dryRun=false} to actually write.
 * The request body is the film list produced by
 * scripts/wikidata_telugu_dry_run.py (its /tmp cache format).
 *
 * <p>Dry-run is synchronous (read-only matching is fast). The write
 * runs as a background job: every synchronous write size exceeded
 * the proxy timeout live on Dec 12, 2026 (502, nothing committed),
 * so {@code dryRun=false} returns 202 + jobId immediately and the
 * caller polls {@code GET /wikidata-import/jobs/{jobId}}. Only one
 * write job at a time; a concurrent start gets 409.
 *
 * <p>Preferred write start is {@code POST /wikidata-import/jobs}
 * with a small {@code {"payloadUrl": "..."}} body: POSTing the
 * full 2.25MB payload through the Vercel rewrite proxy never
 * returned the 202 live on Dec 12, 2026 (502 after ~2 min), so
 * the backend fetches the committed payload itself, server-side,
 * on the job thread. URL host is allowlisted
 * (raw.githubusercontent.com) in the job service.
 */
@RestController
@RequestMapping("/api/v1/admin")
@Tag(name = "Admin", description = "Administrative operations (ADMIN role required)")
public class WikidataImportAdminController {

    private final WikidataCatalogImportService importService;
    private final WikidataImportJobService jobService;
    private final UserRepository userRepository;

    public WikidataImportAdminController(WikidataCatalogImportService importService,
                                         WikidataImportJobService jobService,
                                         UserRepository userRepository) {
        this.importService = importService;
        this.jobService = jobService;
        this.userRepository = userRepository;
    }

    @PostMapping("/wikidata-import")
    @Operation(summary = "Import Wikidata Telugu films into context tier (ADMIN only, dry-run by default; write is async, 202 + jobId)")
    public ResponseEntity<ApiResponse<?>> wikidataImport(
            @RequestBody List<WikidataFilm> films,
            @RequestParam(defaultValue = "true") boolean dryRun,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        if (dryRun) {
            WikidataCatalogImportService.ImportResult result =
                    importService.importFilms(films, true);
            return ResponseEntity.ok(ApiResponse.ok(result));
        }
        Optional<WikidataImportJobService.JobView> job =
                jobService.start(films);
        if (job.isEmpty()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(
                            "A Wikidata import job is already running"));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(job.get()));
    }

    /** Small-body write start: {@code {"payloadUrl": "https://..."}}. */
    public record StartJobRequest(String payloadUrl) {
    }

    @PostMapping("/wikidata-import/jobs")
    @Operation(summary = "Start Wikidata import write job from payload URL (ADMIN only, 202 + jobId)")
    public ResponseEntity<ApiResponse<?>> startWikidataImportJob(
            @RequestBody StartJobRequest request,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        Optional<WikidataImportJobService.JobView> job;
        try {
            job = jobService.startFromUrl(
                    request == null ? null : request.payloadUrl());
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error(e.getMessage()));
        }
        if (job.isEmpty()) {
            return ResponseEntity.status(HttpStatus.CONFLICT)
                    .body(ApiResponse.error(
                            "A Wikidata import job is already running"));
        }
        return ResponseEntity.status(HttpStatus.ACCEPTED)
                .body(ApiResponse.ok(job.get()));
    }

    @GetMapping("/wikidata-import/jobs/{jobId}")
    @Operation(summary = "Wikidata import job status (ADMIN only)")
    public ResponseEntity<ApiResponse<?>> wikidataImportJob(
            @PathVariable String jobId,
            Authentication authentication) {
        if (!isAdmin(authentication)) {
            return ResponseEntity.status(403)
                    .body(ApiResponse.error("Admin access required"));
        }
        Optional<WikidataImportJobService.JobView> job =
                jobService.get(jobId);
        if (job.isEmpty()) {
            return ResponseEntity.status(HttpStatus.NOT_FOUND)
                    .body(ApiResponse.error("Unknown import job: " + jobId));
        }
        return ResponseEntity.ok(ApiResponse.ok(job.get()));
    }

    private boolean isAdmin(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()) {
            return false;
        }
        Optional<User> user = userRepository.findByEmail(authentication.getName());
        return user.isPresent() && user.get().getRole() == UserRole.ADMIN;
    }
}
