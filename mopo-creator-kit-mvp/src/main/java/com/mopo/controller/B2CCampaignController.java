package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.MovieReviewRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import com.mopo.service.GamificationService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.util.*;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/b2c/campaigns")
public class B2CCampaignController {

    private final CampaignService campaignService;
    private final CampaignAnalyticsService analyticsService;
    private final UserRepository userRepository;
    private final MovieReviewRepository movieReviewRepository;
    private final GamificationService gamificationService;

    public B2CCampaignController(CampaignService campaignService,
                                  CampaignAnalyticsService analyticsService,
                                  UserRepository userRepository,
                                  MovieReviewRepository movieReviewRepository,
                                  GamificationService gamificationService) {
        this.campaignService = campaignService;
        this.analyticsService = analyticsService;
        this.userRepository = userRepository;
        this.movieReviewRepository = movieReviewRepository;
        this.gamificationService = gamificationService;
    }

    @GetMapping
    public String listCampaigns(Authentication authentication, Model model) {
        User user = getUser(authentication);
        model.addAttribute("user", user);
        model.addAttribute("liveCampaigns", campaignService.getLiveCampaigns());
        model.addAttribute("allCampaigns", campaignService.getAllPublicCampaigns());
        model.addAttribute("campaignService", campaignService);

        if (user != null) {
            Set<Long> enteredIds = campaignService.getUserEnteredCampaigns(user.getId())
                    .stream().map(Campaign::getId).collect(Collectors.toSet());
            model.addAttribute("enteredCampaignIds", enteredIds);

            List<CampaignWinner> myWins = new ArrayList<>();
            for (Campaign c : campaignService.getAllPublicCampaigns()) {
                if (campaignService.isWinner(c.getId(), user.getId())) {
                    myWins.addAll(campaignService.getWinners(c.getId()).stream()
                            .filter(w -> w.getUser().getId().equals(user.getId()))
                            .toList());
                }
            }
            model.addAttribute("myWins", myWins);
        } else {
            model.addAttribute("enteredCampaignIds", Set.of());
            model.addAttribute("myWins", List.of());
        }

        return "b2c/campaigns/list";
    }

    @GetMapping("/{id}")
    public String viewCampaign(@PathVariable Long id,
                                @RequestParam(required = false) String ref,
                                Authentication authentication,
                                Model model,
                                HttpServletRequest request) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isEmpty()) {
            return "redirect:/b2c/campaigns";
        }

        Campaign campaign = campaignOpt.get();

        if (user != null) {
            analyticsService.recordView(id, user);
        }

        model.addAttribute("user", user);
        model.addAttribute("campaign", campaign);
        model.addAttribute("enabledActions", campaignService.getEnabledActions(id));
        model.addAttribute("campaignService", campaignService);

        if (campaign.getStatus() == CampaignStatus.WINNERS_SELECTED) {
            model.addAttribute("winners", campaignService.getWinners(id));
        }

        // Process referral if present — credit the referrer when the referred user enters
        if (ref != null && user != null) {
            processReferralEntry(id, ref, user);
        }

        String baseUrl = request.getScheme() + "://" + request.getServerName()
                + (request.getServerPort() != 80 && request.getServerPort() != 443
                ? ":" + request.getServerPort() : "");
        model.addAttribute("shareUrl", campaignService.getShareUrl(id, baseUrl));

        if (user != null) {
            model.addAttribute("hasEntered", campaignService.hasUserEntered(id, user.getId()));
            model.addAttribute("userEntryCount", campaignService.getUserEntryCount(id, user.getId()));
            model.addAttribute("completedActions", campaignService.getCompletedActions(id, user.getId()));
            model.addAttribute("isWinner", campaignService.isWinner(id, user.getId()));
            model.addAttribute("referralCode", campaignService.generateReferralCode(id, user.getId()));
            model.addAttribute("referralUrl", baseUrl + "/b2c/campaigns/" + id + "?ref="
                    + campaignService.generateReferralCode(id, user.getId()));
            model.addAttribute("dailyCheckInCount", campaignService.getDailyCheckInCount(id, user.getId()));
            model.addAttribute("referralCount", campaignService.getReferralCount(id, user.getId()));
            model.addAttribute("fanArtCount", campaignService.getFanArtCount(id, user.getId()));

            if (campaign.getMovie() != null) {
                boolean hasReview = movieReviewRepository.existsByUserIdAndMovieId(
                        user.getId(), campaign.getMovie().getId());
                model.addAttribute("hasMovieReview", hasReview);
            }
        } else {
            model.addAttribute("hasEntered", false);
            model.addAttribute("userEntryCount", 0);
            model.addAttribute("completedActions", Set.of());
            model.addAttribute("isWinner", false);
            model.addAttribute("referralCode", "");
            model.addAttribute("referralUrl", "");
            model.addAttribute("dailyCheckInCount", 0L);
            model.addAttribute("referralCount", 0L);
            model.addAttribute("fanArtCount", 0L);
        }

        long totalParticipants = 0;
        try {
            Map<String, Object> analytics = campaignService.getCampaignAnalytics(id);
            totalParticipants = (long) analytics.get("uniqueParticipants");
        } catch (Exception ignored) {}
        model.addAttribute("totalParticipants", totalParticipants);

        model.addAttribute("fanArtSubmissions", campaignService.getFanArtSubmissions(id));

        return "b2c/campaigns/detail";
    }

    // ──── One-Click Enter ────

    @PostMapping("/{id}/enter")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> enterCampaign(@PathVariable Long id,
                                                              @RequestParam String actionType,
                                                              Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            EntryActionType action = EntryActionType.valueOf(actionType);
            CampaignEntry entry = campaignService.enterCampaign(id, user, action);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", actionType
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Share-to-Earn ────

    @PostMapping("/{id}/share")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> shareCampaign(@PathVariable Long id,
                                                              @RequestParam String platform,
                                                              Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            EntryActionType shareType = switch (platform.toLowerCase()) {
                case "whatsapp" -> EntryActionType.SHARE_WHATSAPP;
                case "instagram" -> EntryActionType.SHARE_INSTAGRAM;
                case "twitter" -> EntryActionType.SHARE_TWITTER;
                default -> throw new IllegalArgumentException("Unsupported platform: " + platform);
            };

            CampaignEntry entry = campaignService.shareOnPlatform(id, user, shareType);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", shareType.name(),
                    "platform", platform
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Daily Check-in ────

    @PostMapping("/{id}/daily-checkin")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> dailyCheckIn(@PathVariable Long id,
                                                             Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            CampaignEntry entry = campaignService.dailyCheckIn(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());
            long checkInCount = campaignService.getDailyCheckInCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", "DAILY_CHECK_IN",
                    "checkInCount", checkInCount
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Watch Trailer ────

    @PostMapping("/{id}/watch-trailer")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> watchTrailer(@PathVariable Long id,
                                                             Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            CampaignEntry entry = campaignService.watchTrailer(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", "WATCH_TRAILER"
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Write Review (credit campaign entry after review posted) ────

    @PostMapping("/{id}/review-entry")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> reviewEntry(@PathVariable Long id,
                                                            Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            Optional<Campaign> campaignOpt = campaignService.findById(id);
            if (campaignOpt.isEmpty() || campaignOpt.get().getMovie() == null) {
                return ResponseEntity.badRequest().body(Map.of("error", "Campaign has no associated movie"));
            }

            boolean hasReview = movieReviewRepository.existsByUserIdAndMovieId(
                    user.getId(), campaignOpt.get().getMovie().getId());
            if (!hasReview) {
                return ResponseEntity.badRequest().body(Map.of(
                        "error", "Please write a review for the movie first",
                        "movieId", campaignOpt.get().getMovie().getId(),
                        "redirectUrl", "/b2c/movies/" + campaignOpt.get().getMovie().getId()
                ));
            }

            CampaignEntry entry = campaignService.enterViaReview(id, user);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", "WRITE_REVIEW"
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Submit Fan Art / UGC ────

    @PostMapping("/{id}/submit-fan-art")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> submitFanArt(@PathVariable Long id,
                                                             @RequestParam(required = false) String submissionUrl,
                                                             @RequestParam(required = false) String submissionText,
                                                             Authentication authentication) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        try {
            CampaignEntry entry = campaignService.submitFanArt(id, user, submissionUrl, submissionText);
            int totalEntries = campaignService.getUserEntryCount(id, user.getId());
            long artCount = campaignService.getFanArtCount(id, user.getId());

            return ResponseEntity.ok(Map.of(
                    "success", true,
                    "entriesEarned", entry.getEntriesEarned(),
                    "totalEntries", totalEntries,
                    "actionType", "SUBMIT_FAN_ART",
                    "submissionCount", artCount
            ));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(Map.of("error", e.getMessage()));
        }
    }

    // ──── Referral code endpoint ────

    @GetMapping("/{id}/referral-code")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> getReferralInfo(@PathVariable Long id,
                                                                Authentication authentication,
                                                                HttpServletRequest request) {
        User user = getUser(authentication);
        if (user == null) {
            return ResponseEntity.badRequest().body(Map.of("error", "Not authenticated"));
        }

        String code = campaignService.generateReferralCode(id, user.getId());
        String baseUrl = request.getScheme() + "://" + request.getServerName()
                + (request.getServerPort() != 80 && request.getServerPort() != 443
                ? ":" + request.getServerPort() : "");
        String referralUrl = baseUrl + "/b2c/campaigns/" + id + "?ref=" + code;

        return ResponseEntity.ok(Map.of(
                "referralCode", code,
                "referralUrl", referralUrl,
                "referralCount", campaignService.getReferralCount(id, user.getId())
        ));
    }

    private void processReferralEntry(Long campaignId, String referralCode, User referredUser) {
        try {
            Map<String, Long> parsed = campaignService.parseReferralCode(referralCode);
            if (parsed == null) return;

            Long refCampaignId = parsed.get("campaignId");
            Long referrerId = parsed.get("userId");

            if (!refCampaignId.equals(campaignId)) return;
            if (referrerId.equals(referredUser.getId())) return;

            userRepository.findById(referrerId).ifPresent(referrer ->
                    campaignService.processReferral(campaignId, referrer, referredUser));
        } catch (Exception ignored) {
        }
    }

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }
}
