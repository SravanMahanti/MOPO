package com.mopo.controller.api.v1;

import com.mopo.entity.DmcaAuthorization;
import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.repository.DmcaTakedownRepository;
import com.mopo.service.*;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/piracy-protection")
@Tag(name = "Piracy Protection", description = "DMCA takedown and content protection system")
public class PiracyProtectionApiController {

    private static final Logger logger = LoggerFactory.getLogger(PiracyProtectionApiController.class);

    private final DmcaAuthorizationService authorizationService;
    private final DmcaNoticeGeneratorService noticeGeneratorService;
    private final DmcaTakedownRepository takedownRepository;
    private final TakedownSubmissionService submissionService;
    private final PiracyMonitoringService monitoringService;
    private final TakedownAnalyticsService analyticsService;

    public PiracyProtectionApiController(
            DmcaAuthorizationService authorizationService,
            DmcaNoticeGeneratorService noticeGeneratorService,
            DmcaTakedownRepository takedownRepository,
            TakedownSubmissionService submissionService,
            PiracyMonitoringService monitoringService,
            TakedownAnalyticsService analyticsService) {
        this.authorizationService = authorizationService;
        this.noticeGeneratorService = noticeGeneratorService;
        this.takedownRepository = takedownRepository;
        this.submissionService = submissionService;
        this.monitoringService = monitoringService;
        this.analyticsService = analyticsService;
    }

    // ===== AUTHORIZATION ENDPOINTS =====

    @PostMapping("/authorize")
    @Operation(summary = "Create DMCA authorization", description = "Authorize MOPO to submit DMCA takedowns on your behalf")
    public ResponseEntity<?> createAuthorization(
            @RequestBody Map<String, Object> request,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);

            String copyrightOwnerName = (String) request.get("copyrightOwnerName");
            String copyrightOwnerEmail = (String) request.get("copyrightOwnerEmail");
            String copyrightRegistrationNumber = (String) request.get("copyrightRegistrationNumber");
            Long movieId = request.get("movieId") != null ? Long.valueOf(request.get("movieId").toString()) : null;
            String digitalSignature = (String) request.get("digitalSignature");
            String ipAddress = (String) request.getOrDefault("ipAddress", "0.0.0.0");

            DmcaAuthorization auth_obj = authorizationService.createAuthorization(
                userId, movieId, copyrightOwnerName, copyrightOwnerEmail,
                copyrightRegistrationNumber, digitalSignature, ipAddress);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", auth_obj
            ));
        } catch (Exception e) {
            logger.error("Error creating authorization: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/authorizations")
    @Operation(summary = "List active authorizations", description = "Get all active DMCA authorizations for the user")
    public ResponseEntity<?> getAuthorizations(Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            List<DmcaAuthorization> authorizations = authorizationService.getActiveAuthorizations(userId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", authorizations
            ));
        } catch (Exception e) {
            logger.error("Error retrieving authorizations: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @DeleteMapping("/authorize/{id}")
    @Operation(summary = "Revoke authorization", description = "Revoke a DMCA authorization")
    public ResponseEntity<?> revokeAuthorization(
            @PathVariable Long id,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            authorizationService.revokeAuthorization(id, userId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Authorization revoked"
            ));
        } catch (Exception e) {
            logger.error("Error revoking authorization: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/authorize/check/{movieId}")
    @Operation(summary = "Check authorization", description = "Check if user is authorized for a movie")
    public ResponseEntity<?> checkAuthorization(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            boolean authorized = authorizationService.isAuthorizedForMovie(userId, movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "authorized", authorized
            ));
        } catch (Exception e) {
            logger.error("Error checking authorization: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    // ===== TAKEDOWN ENDPOINTS =====

    @PostMapping("/takedown/generate")
    @Operation(summary = "Generate DMCA notice", description = "Generate a DMCA takedown notice for an infringing URL")
    public ResponseEntity<?> generateDmcaNotice(
            @RequestBody Map<String, Object> request,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            Long movieId = Long.valueOf(request.get("movieId").toString());
            String infringingUrl = (String) request.get("infringingUrl");
            String movieTitle = (String) request.get("movieTitle");
            String noticeType = (String) request.getOrDefault("noticeType", "DMCA_USA");

            // Get authorization (simplified - in production, verify actual authorization)
            long authorizationId = Long.parseLong(
                    String.valueOf(request.getOrDefault("authorizationId", "1")));
            Optional<DmcaAuthorization> authOpt = authorizationService
                .getAuthorizationById(authorizationId);

            DmcaAuthorization auth_obj = authOpt.orElse(new DmcaAuthorization(userId, "Default Owner", "owner@example.com"));

            String noticeText = "";
            switch (noticeType) {
                case "EU_DSA" -> noticeText = noticeGeneratorService.generateEuDsaNotice(auth_obj, infringingUrl, movieTitle);
                case "GOOGLE_SEARCH_REMOVAL" -> noticeText = noticeGeneratorService.generateGoogleRemovalRequest(auth_obj, infringingUrl, movieTitle);
                case "ISP_BLOCKING" -> noticeText = noticeGeneratorService.generateIspBlockingRequest(auth_obj, infringingUrl, movieTitle, "US");
                default -> noticeText = noticeGeneratorService.generateDmcaNotice(auth_obj, infringingUrl, movieTitle);
            }

            DmcaTakedownNotice notice = new DmcaTakedownNotice();
            notice.setUserId(userId);
            notice.setMovieId(movieId);
            notice.setMovieTitle(movieTitle);
            notice.setInfringingUrl(infringingUrl);
            notice.setHostingProvider(noticeGeneratorService.extractHostingProvider(infringingUrl));
            notice.setHostingProviderEmail(noticeGeneratorService.getKnownAbuseEmail(notice.getHostingProvider()));
            notice.setNoticeType(noticeType);
            notice.setNoticeText(noticeText);
            notice.setStatus("DRAFT");

            DmcaTakedownNotice saved = takedownRepository.save(notice);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", saved
            ));
        } catch (Exception e) {
            logger.error("Error generating notice: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @PostMapping("/takedown/submit/{noticeId}")
    @Operation(summary = "Submit takedown notice", description = "Submit a generated takedown notice")
    public ResponseEntity<?> submitNotice(
            @PathVariable Long noticeId,
            Authentication auth) {
        try {
            submissionService.submitDmcaNotice(noticeId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Notice submitted"
            ));
        } catch (Exception e) {
            logger.error("Error submitting notice: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @PostMapping("/takedown/bulk-submit")
    @Operation(summary = "Submit multiple notices", description = "Submit multiple takedown notices at once")
    public ResponseEntity<?> bulkSubmit(
            @RequestBody Map<String, Object> request,
            Authentication auth) {
        try {
            @SuppressWarnings("unchecked")
            List<Long> noticeIds = (List<Long>) request.get("noticeIds");
            submissionService.submitBulkNotices(noticeIds);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Notices submitted"
            ));
        } catch (Exception e) {
            logger.error("Error submitting bulk notices: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/takedown/notices")
    @Operation(summary = "List takedown notices", description = "Get user's takedown notices with pagination")
    public ResponseEntity<?> getNotices(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            Page<DmcaTakedownNotice> notices = takedownRepository
                .findByUserIdOrderByCreatedAtDesc(userId, PageRequest.of(page, size));

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", notices
            ));
        } catch (Exception e) {
            logger.error("Error retrieving notices: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/takedown/notices/{id}")
    @Operation(summary = "Get notice details", description = "Get detailed information about a specific notice")
    public ResponseEntity<?> getNotice(
            @PathVariable Long id,
            Authentication auth) {
        try {
            Optional<DmcaTakedownNotice> notice = takedownRepository.findById(id);

            if (notice.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Notice not found"
                ));
            }

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", notice.get()
            ));
        } catch (Exception e) {
            logger.error("Error retrieving notice: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @PutMapping("/takedown/notices/{id}/status")
    @Operation(summary = "Update notice status", description = "Manually update the status of a notice")
    public ResponseEntity<?> updateNoticeStatus(
            @PathVariable Long id,
            @RequestBody Map<String, Object> request,
            Authentication auth) {
        try {
            Optional<DmcaTakedownNotice> opt = takedownRepository.findById(id);
            if (opt.isEmpty()) {
                return ResponseEntity.badRequest().body(Map.of(
                    "success", false,
                    "error", "Notice not found"
                ));
            }

            DmcaTakedownNotice notice = opt.get();
            String newStatus = (String) request.get("status");
            notice.setStatus(newStatus);
            takedownRepository.save(notice);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", notice
            ));
        } catch (Exception e) {
            logger.error("Error updating notice status: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @PostMapping("/takedown/notices/{id}/escalate")
    @Operation(summary = "Escalate to legal", description = "Escalate a notice to the legal team")
    public ResponseEntity<?> escalateToLegal(
            @PathVariable Long id,
            Authentication auth) {
        try {
            submissionService.escalateToLegal(id);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "message", "Notice escalated to legal"
            ));
        } catch (Exception e) {
            logger.error("Error escalating notice: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    // ===== MONITORING ENDPOINTS =====

    @PostMapping("/monitoring/enable/{movieId}")
    @Operation(summary = "Enable monitoring", description = "Enable continuous monitoring for a movie")
    public ResponseEntity<?> enableMonitoring(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            Map<String, Object> result = monitoringService.monitorMovie(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", result
            ));
        } catch (Exception e) {
            logger.error("Error enabling monitoring: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @PostMapping("/monitoring/scan/{movieId}")
    @Operation(summary = "Trigger scan", description = "Trigger an immediate piracy scan for a movie")
    public ResponseEntity<?> triggerScan(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            Map<String, Object> result = monitoringService.monitorMovie(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", result
            ));
        } catch (Exception e) {
            logger.error("Error triggering scan: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/monitoring/status/{movieId}")
    @Operation(summary = "Get monitoring status", description = "Get detailed monitoring status for a movie")
    public ResponseEntity<?> getMonitoringStatus(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            Map<String, Object> status = monitoringService.getMonitoringStatus(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", status
            ));
        } catch (Exception e) {
            logger.error("Error retrieving monitoring status: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    // ===== DASHBOARD ENDPOINTS =====

    @GetMapping("/dashboard/stats")
    @Operation(summary = "Get dashboard stats", description = "Get comprehensive takedown analytics")
    public ResponseEntity<?> getDashboardStats(Authentication auth) {
        try {
            Long userId = extractUserId(auth);
            Map<String, Object> stats = analyticsService.getDashboardStats(userId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", stats
            ));
        } catch (Exception e) {
            logger.error("Error retrieving dashboard stats: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    @GetMapping("/dashboard/movie/{movieId}")
    @Operation(summary = "Get movie protection status", description = "Get protection status for a specific movie")
    public ResponseEntity<?> getMovieProtectionStatus(
            @PathVariable Long movieId,
            Authentication auth) {
        try {
            Map<String, Object> status = analyticsService.getMovieProtectionStatus(movieId);

            return ResponseEntity.ok(Map.of(
                "success", true,
                "data", status
            ));
        } catch (Exception e) {
            logger.error("Error retrieving movie protection status: {}", e.getMessage());
            return ResponseEntity.badRequest().body(Map.of(
                "success", false,
                "error", e.getMessage()
            ));
        }
    }

    private Long extractUserId(Authentication auth) {
        // Extract user ID from JWT token or authentication context
        // For now, return a placeholder
        if (auth != null && auth.getPrincipal() instanceof Map) {
            @SuppressWarnings("unchecked")
            Map<String, Object> userMap = (Map<String, Object>) auth.getPrincipal();
            if (userMap.containsKey("userId")) {
                return Long.valueOf(userMap.get("userId").toString());
            }
        }
        return 1L;
    }
}
