package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;

@Controller
@RequestMapping("/b2b/campaigns")
public class B2BCampaignController {

    private final CampaignService campaignService;
    private final CampaignAnalyticsService analyticsService;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;

    public B2BCampaignController(CampaignService campaignService,
                                  CampaignAnalyticsService analyticsService,
                                  UserRepository userRepository,
                                  MovieRepository movieRepository) {
        this.campaignService = campaignService;
        this.analyticsService = analyticsService;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
    }

    @GetMapping
    public String listCampaigns(Authentication authentication, Model model) {
        User user = getUser(authentication);
        model.addAttribute("user", user);
        model.addAttribute("campaigns", campaignService.getStudioCampaigns(user.getId()));
        model.addAttribute("stats", campaignService.getStudioOverviewStats(user.getId()));
        model.addAttribute("campaignService", campaignService);
        return "b2b/campaigns/list";
    }

    @GetMapping("/create")
    public String createForm(Authentication authentication, Model model) {
        User user = getUser(authentication);
        model.addAttribute("user", user);
        model.addAttribute("movies", movieRepository.findAll());
        model.addAttribute("campaignTypes", CampaignType.values());
        model.addAttribute("selectionMethods", WinnerSelectionMethod.values());
        model.addAttribute("actionTypes", EntryActionType.values());
        model.addAttribute("campaignService", campaignService);
        return "b2b/campaigns/create";
    }

    @PostMapping("/create")
    public String createCampaign(@RequestParam String title,
                                  @RequestParam(required = false) String description,
                                  @RequestParam String campaignType,
                                  @RequestParam(required = false) String prizeDescription,
                                  @RequestParam(required = false) String imageUrl,
                                  @RequestParam(required = false) Long movieId,
                                  @RequestParam(required = false) String winnerSelectionMethod,
                                  @RequestParam(defaultValue = "1") Integer winnerCount,
                                  @RequestParam(required = false) Integer maxEntries,
                                  @RequestParam(required = false) String geoRestriction,
                                  @RequestParam(required = false) String startDate,
                                  @RequestParam(required = false) String endDate,
                                  @RequestParam(required = false) List<String> entryActions,
                                  Authentication authentication,
                                  RedirectAttributes redirectAttributes) {
        User user = getUser(authentication);

        Campaign campaign = new Campaign();
        campaign.setTitle(title);
        campaign.setDescription(description);
        campaign.setCampaignType(CampaignType.valueOf(campaignType));
        campaign.setPrizeDescription(prizeDescription);
        campaign.setImageUrl(imageUrl);
        campaign.setCreatedBy(user);
        campaign.setWinnerCount(winnerCount);
        campaign.setMaxEntries(maxEntries);
        campaign.setGeoRestriction(geoRestriction);

        if (winnerSelectionMethod != null && !winnerSelectionMethod.isEmpty()) {
            campaign.setWinnerSelectionMethod(WinnerSelectionMethod.valueOf(winnerSelectionMethod));
        }

        if (movieId != null) {
            movieRepository.findById(movieId).ifPresent(campaign::setMovie);
        }

        if (startDate != null && !startDate.isEmpty()) {
            try { campaign.setStartDate(LocalDateTime.parse(startDate)); } catch (DateTimeParseException ignored) {}
        }
        if (endDate != null && !endDate.isEmpty()) {
            try { campaign.setEndDate(LocalDateTime.parse(endDate)); } catch (DateTimeParseException ignored) {}
        }

        List<EntryActionType> actions = new ArrayList<>();
        if (entryActions != null) {
            for (String a : entryActions) {
                try { actions.add(EntryActionType.valueOf(a)); } catch (IllegalArgumentException ignored) {}
            }
        }

        campaignService.createCampaign(campaign, actions);
        redirectAttributes.addFlashAttribute("success", "Campaign created successfully!");
        return "redirect:/b2b/campaigns";
    }

    @GetMapping("/{id}")
    public String viewCampaign(@PathVariable Long id, Authentication authentication, Model model) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            return "redirect:/b2b/campaigns";
        }

        Campaign campaign = campaignOpt.get();
        model.addAttribute("user", user);
        model.addAttribute("campaign", campaign);
        model.addAttribute("analytics", campaignService.getCampaignAnalytics(id));
        model.addAttribute("winners", campaignService.getWinners(id));
        model.addAttribute("enabledActions", campaignService.getEnabledActions(id));
        model.addAttribute("campaignService", campaignService);
        return "b2b/campaigns/detail";
    }

    @PostMapping("/{id}/activate")
    public String activate(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isPresent() && campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            campaignService.activateCampaign(id);
            redirectAttributes.addFlashAttribute("success", "Campaign is now live!");
        }
        return "redirect:/b2b/campaigns/" + id;
    }

    @PostMapping("/{id}/end")
    public String end(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isPresent() && campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            campaignService.endCampaign(id);
            redirectAttributes.addFlashAttribute("success", "Campaign ended.");
        }
        return "redirect:/b2b/campaigns/" + id;
    }

    @PostMapping("/{id}/select-winners")
    public String selectWinners(@PathVariable Long id, Authentication authentication, RedirectAttributes redirectAttributes) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isPresent() && campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            try {
                List<CampaignWinner> winners = campaignService.selectWinners(id);
                redirectAttributes.addFlashAttribute("success", winners.size() + " winner(s) selected!");
            } catch (IllegalStateException e) {
                redirectAttributes.addFlashAttribute("error", e.getMessage());
            }
        }
        return "redirect:/b2b/campaigns/" + id;
    }

    @GetMapping("/{id}/analytics")
    public String analyticsDashboard(@PathVariable Long id, Authentication authentication, Model model) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            return "redirect:/b2b/campaigns";
        }

        Campaign campaign = campaignOpt.get();
        model.addAttribute("user", user);
        model.addAttribute("campaign", campaign);
        // Template expects "analytics", "funnel", "conversion", "comparison" (not a single "a" map).
        model.addAttribute("analytics", analyticsService.getFullAnalytics(id));
        model.addAttribute("funnel", analyticsService.getEngagementFunnel(id));
        model.addAttribute("conversion", analyticsService.getConversionTracking(id, user.getId()));
        model.addAttribute("comparison", analyticsService.getCampaignComparison(id, user.getId()));
        model.addAttribute("campaignService", campaignService);
        return "b2b/campaigns/analytics";
    }

    @GetMapping("/{id}/analytics/data")
    @ResponseBody
    public ResponseEntity<Map<String, Object>> analyticsData(@PathVariable Long id, Authentication authentication) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
            return ResponseEntity.notFound().build();
        }

        return ResponseEntity.ok(analyticsService.getFullAnalytics(id));
    }

    private User getUser(Authentication authentication) {
        return userRepository.findByEmail(authentication.getName()).orElseThrow();
    }
}
