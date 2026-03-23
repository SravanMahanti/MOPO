package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.CampaignDto;
import com.mopo.entity.*;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/b2b/campaigns")
@Tag(name = "B2B Campaigns", description = "Campaign management for studios")
public class B2BCampaignApiController {

    private final CampaignService campaignService;
    private final CampaignAnalyticsService analyticsService;
    private final UserRepository userRepository;
    private final MovieRepository movieRepository;

    public B2BCampaignApiController(CampaignService campaignService,
                                    CampaignAnalyticsService analyticsService,
                                    UserRepository userRepository,
                                    MovieRepository movieRepository) {
        this.campaignService = campaignService;
        this.analyticsService = analyticsService;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
    }

    @GetMapping
    @Operation(summary = "List campaigns created by the current user")
    public ResponseEntity<ApiResponse<Map<String, Object>>> listCampaigns(Authentication authentication) {
        try {
            if (authentication == null || !authentication.isAuthenticated()) {
                return ResponseEntity.status(401)
                        .body(ApiResponse.error("Authentication required"));
            }
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            List<CampaignDto> campaigns = campaignService.getStudioCampaigns(user.getId()).stream()
                    .map(CampaignDto::from)
                    .collect(Collectors.toList());

            Map<String, Object> data = Map.of(
                    "campaigns", campaigns,
                    "stats", campaignService.getStudioOverviewStats(user.getId())
            );
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to list campaigns: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get campaign detail with entries and winners")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCampaignDetail(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Campaign> campaignOpt = campaignService.findById(id);

            if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }

            Campaign campaign = campaignOpt.get();
            Map<String, Object> data = Map.of(
                    "campaign", CampaignDto.from(campaign),
                    "analytics", campaignService.getCampaignAnalytics(id),
                    "winners", campaignService.getWinners(id),
                    "enabledActions", campaignService.getEnabledActions(id)
            );
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get campaign: " + e.getMessage()));
        }
    }

    @PostMapping
    @Operation(summary = "Create a new campaign")
    public ResponseEntity<ApiResponse<CampaignDto>> createCampaign(
            @RequestParam String title,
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
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();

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

            Campaign created = campaignService.createCampaign(campaign, actions);
            return ResponseEntity.ok(ApiResponse.ok(CampaignDto.from(created), "Campaign created successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to create campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Activate a campaign")
    public ResponseEntity<ApiResponse<CampaignDto>> activateCampaign(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Campaign> campaignOpt = campaignService.findById(id);

            if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }

            Campaign activated = campaignService.activateCampaign(id);
            return ResponseEntity.ok(ApiResponse.ok(CampaignDto.from(activated), "Campaign is now live."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to activate campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/end")
    @Operation(summary = "End a campaign")
    public ResponseEntity<ApiResponse<CampaignDto>> endCampaign(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Campaign> campaignOpt = campaignService.findById(id);

            if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }

            Campaign ended = campaignService.endCampaign(id);
            return ResponseEntity.ok(ApiResponse.ok(CampaignDto.from(ended), "Campaign ended."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to end campaign: " + e.getMessage()));
        }
    }

    @PostMapping("/{id}/select-winners")
    @Operation(summary = "Select winners for a campaign")
    public ResponseEntity<ApiResponse<List<CampaignWinner>>> selectWinners(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Campaign> campaignOpt = campaignService.findById(id);

            if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }

            List<CampaignWinner> winners = campaignService.selectWinners(id);
            return ResponseEntity.ok(ApiResponse.ok(winners, winners.size() + " winner(s) selected."));
        } catch (IllegalStateException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to select winners: " + e.getMessage()));
        }
    }

    @GetMapping("/{id}/analytics")
    @Operation(summary = "Get full campaign analytics data")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getCampaignAnalytics(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            Optional<Campaign> campaignOpt = campaignService.findById(id);

            if (campaignOpt.isEmpty() || !campaignOpt.get().getCreatedBy().getId().equals(user.getId())) {
                return ResponseEntity.notFound().build();
            }

            Map<String, Object> analytics = analyticsService.getFullAnalytics(id);
            return ResponseEntity.ok(ApiResponse.ok(analytics));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to get analytics: " + e.getMessage()));
        }
    }
}
