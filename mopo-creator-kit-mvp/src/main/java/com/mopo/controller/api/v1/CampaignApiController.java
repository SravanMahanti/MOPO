package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.CampaignDto;
import com.mopo.entity.*;
import com.mopo.repository.MovieReviewRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/campaigns")
@Tag(name = "Campaigns", description = "Campaign browsing and participation")
public class CampaignApiController {

    private final CampaignService campaignService;
    private final CampaignAnalyticsService analyticsService;
    private final UserRepository userRepository;
    private final MovieReviewRepository movieReviewRepository;

    public CampaignApiController(CampaignService campaignService,
                                 CampaignAnalyticsService analyticsService,
                                 UserRepository userRepository,
                                 MovieReviewRepository movieReviewRepository) {
        this.campaignService = campaignService;
        this.analyticsService = analyticsService;
        this.userRepository = userRepository;
        this.movieReviewRepository = movieReviewRepository;
    }

    @GetMapping
    @Operation(summary = "List all public campaigns")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listCampaigns(Authentication authentication) {
        try {
            User user = getUser(authentication);

            List<CampaignDto> liveCampaigns = campaignService.getLiveCampaigns().stream()
                    .map(CampaignDto::from).toList();
            List<CampaignDto> allCampaigns = campaignService.getAllPublicCampaigns().stream()
                    .map(CampaignDto::from).toList();

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("liveCampaigns", liveCampaigns);
            data.put("allCampaigns", allCampaigns);

            if (user != null) {
                Set<Long> enteredIds = campaignService.getUserEnteredCampaigns(user.getId())
                        .stream().map(Campaign::getId).collect(Collectors.toSet());
                data.put("enteredCampaignIds", enteredIds);
            }

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list campaigns: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get campaign details")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCampaign(
            @PathVariable Long id, Authentication authentication) {
        try {
            Optional<Campaign> campaignOpt = campaignService.findById(id);
            if (campaignOpt.isEmpty()) {
                return ResponseEntity.status(404).body(ApiResponse.error("Campaign not found"));
            }

            Campaign campaign = campaignOpt.get();
            User user = getUser(authentication);

            if (user != null) {
                analyticsService.recordView(id, user);
            }

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("campaign", CampaignDto.from(campaign));
            data.put("enabledActions", campaignService.getEnabledActions(id).stream()
                    .map(a -> Map.of(
                            "actionType", a.getActionType().name(),
                            "entriesAwarded", a.getEntriesAwarded()))
                    .toList());

            if (campaign.getStatus() == CampaignStatus.WINNERS_SELECTED) {
                data.put("winners", campaignService.getWinners(id).stream().map(w -> Map.of(
                        "userId", w.getUser().getId(),
                        "userName", w.getUser().getName(),
                        "rank", w.getRank(),
                        "totalEntries", w.getTotalEntries()
                )).toList());
            }

            if (user != null) {
                data.put("hasEntered", campaignService.hasUserEntered(id, user.getId()));
                data.put("userEntryCount", campaignService.getUserEntryCount(id, user.getId()));
                data.put("completedActions", campaignService.getCompletedActions(id, user.getId())
                        .stream().map(Enum::name).toList());
                data.put("isWinner", campaignService.isWinner(id, user.getId()));
                data.put("dailyCheckInCount", campaignService.getDailyCheckInCount(id, user.getId()));
                data.put("referralCount", campaignService.getReferralCount(id, user.getId()));
                data.put("fanArtCount", campaignService.getFanArtCount(id, user.getId()));

                if (campaign.getMovie() != null) {
                    boolean hasReview = movieReviewRepository.existsByUserIdAndMovieId(
                            user.getId(), campaign.getMovie().getId());
                    data.put("hasMovieReview", hasReview);
                }
            }

            long totalParticipants = 0;
            try {
                Map<String, Object> analytics = campaignService.getCampaignAnalytics(id);
                totalParticipants = ((Number) analytics.get("uniqueParticipants")).longValue();
            } catch (Exception ignored) {}
            data.put("totalParticipants", totalParticipants);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/enter")
    @Operation(summary = "Enter a campaign with a specific action")
    public ResponseEntity<ApiResponse<Map<String, Object>>> enterCampaign(
            @PathVariable Long id,
            @RequestParam(required = false) String actionType,
            @RequestBody(required = false) Map<String, String> body,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            // The B2C page sends actionType in the JSON body; the query param
            // stays supported for backward compatibility.
            if (actionType == null && body != null) {
                actionType = body.get("actionType");
            }
            if (actionType == null || actionType.isBlank()) {
                throw new IllegalArgumentException("actionType is required");
            }
            EntryActionType action = EntryActionType.valueOf(actionType);
            CampaignEntry entry = campaignService.enterCampaign(id, user, action);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", actionType);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to enter campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/share")
    @Operation(summary = "Share a campaign on social media")
    public ResponseEntity<ApiResponse<Map<String, Object>>> shareCampaign(
            @PathVariable Long id,
            @RequestParam String platform,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);

            EntryActionType shareType = switch (platform.toLowerCase()) {
                case "whatsapp" -> EntryActionType.SHARE_WHATSAPP;
                case "instagram" -> EntryActionType.SHARE_INSTAGRAM;
                case "twitter" -> EntryActionType.SHARE_TWITTER;
                default -> throw new IllegalArgumentException("Unsupported platform: " + platform);
            };

            CampaignEntry entry = campaignService.shareOnPlatform(id, user, shareType);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", shareType.name());
            data.put("platform", platform);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to share campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/daily-checkin")
    @Operation(summary = "Daily check-in for bonus entries")
    public ResponseEntity<ApiResponse<Map<String, Object>>> dailyCheckIn(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            CampaignEntry entry = campaignService.dailyCheckIn(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());
            long checkInCount = campaignService.getDailyCheckInCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", "DAILY_CHECK_IN");
            data.put("checkInCount", checkInCount);

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to check in: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/watch-trailer")
    @Operation(summary = "Earn entries for watching trailer")
    public ResponseEntity<ApiResponse<Map<String, Object>>> watchTrailer(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            CampaignEntry entry = campaignService.watchTrailer(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", "WATCH_TRAILER");

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to record trailer watch: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/review-entry")
    @Operation(summary = "Earn entries by writing a review for the campaign movie")
    public ResponseEntity<ApiResponse<Map<String, Object>>> reviewEntry(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            Optional<Campaign> campaignOpt = campaignService.findById(id);
            if (campaignOpt.isEmpty() || campaignOpt.get().getMovie() == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Campaign has no associated movie"));
            }

            boolean hasReview = movieReviewRepository.existsByUserIdAndMovieId(
                    user.getId(), campaignOpt.get().getMovie().getId());
            if (!hasReview) {
                Map<String, Object> errorData = new LinkedHashMap<>();
                errorData.put("movieId", campaignOpt.get().getMovie().getId());
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Please write a review for the movie first",
                                "Review required for movie ID " + campaignOpt.get().getMovie().getId()));
            }

            CampaignEntry entry = campaignService.enterViaReview(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", "WRITE_REVIEW");

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to record review entry: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/submit-fan-art")
    @Operation(summary = "Submit fan art or UGC for campaign entries")
    public ResponseEntity<ApiResponse<Map<String, Object>>> submitFanArt(
            @PathVariable Long id,
            @RequestBody Map<String, String> request,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String submissionUrl = request.get("submissionUrl");
            String submissionText = request.get("submissionText");
            String videoUrl = request.get("videoUrl");
            String platform = request.get("platform");
            String hashtag = request.get("hashtag");

            CampaignEntry entry = campaignService.submitFanArt(id, user, submissionUrl,
                    submissionText, videoUrl, platform, hashtag);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());
            long artCount = campaignService.getFanArtCount(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("entriesEarned", entry.getEntriesEarned());
            data.put("totalEntries", totalEntries);
            data.put("actionType", "SUBMIT_FAN_ART");
            data.put("submissionCount", artCount);
            if (entry.getVideoUrl() != null) {
                data.put("videoUrl", entry.getVideoUrl());
            }

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to submit fan art: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/referral-code")
    @Operation(summary = "Get referral code and URL for a campaign")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getReferralInfo(
            @PathVariable Long id, Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            String code = campaignService.generateReferralCode(id, user.getId());

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("referralCode", code);
            data.put("referralCount", campaignService.getReferralCount(id, user.getId()));

            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get referral info: " + e.getMessage()));
        }
    }

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
