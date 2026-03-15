package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignService;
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
    private final UserRepository userRepository;

    public B2CCampaignController(CampaignService campaignService, UserRepository userRepository) {
        this.campaignService = campaignService;
        this.userRepository = userRepository;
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
    public String viewCampaign(@PathVariable Long id, Authentication authentication, Model model) {
        User user = getUser(authentication);
        Optional<Campaign> campaignOpt = campaignService.findById(id);
        if (campaignOpt.isEmpty()) {
            return "redirect:/b2c/campaigns";
        }

        Campaign campaign = campaignOpt.get();
        model.addAttribute("user", user);
        model.addAttribute("campaign", campaign);
        model.addAttribute("enabledActions", campaignService.getEnabledActions(id));
        model.addAttribute("campaignService", campaignService);

        if (campaign.getStatus() == CampaignStatus.WINNERS_SELECTED) {
            model.addAttribute("winners", campaignService.getWinners(id));
        }

        if (user != null) {
            model.addAttribute("hasEntered", campaignService.hasUserEntered(id, user.getId()));
            model.addAttribute("userEntryCount", campaignService.getUserEntryCount(id, user.getId()));
            model.addAttribute("completedActions", campaignService.getCompletedActions(id, user.getId()));
            model.addAttribute("isWinner", campaignService.isWinner(id, user.getId()));
        } else {
            model.addAttribute("hasEntered", false);
            model.addAttribute("userEntryCount", 0);
            model.addAttribute("completedActions", Set.of());
            model.addAttribute("isWinner", false);
        }

        long totalParticipants = 0;
        try {
            Map<String, Object> analytics = campaignService.getCampaignAnalytics(id);
            totalParticipants = (long) analytics.get("uniqueParticipants");
        } catch (Exception ignored) {}
        model.addAttribute("totalParticipants", totalParticipants);

        return "b2c/campaigns/detail";
    }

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

    private User getUser(Authentication authentication) {
        if (authentication == null) return null;
        return userRepository.findByEmail(authentication.getName()).orElse(null);
    }
}
