package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.CampaignDto;
import com.mopo.dto.api.QuizQuestionForm;
import com.mopo.entity.*;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import com.mopo.service.QuizService;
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
    private final QuizService quizService;

    public B2BCampaignApiController(CampaignService campaignService,
                                    CampaignAnalyticsService analyticsService,
                                    UserRepository userRepository,
                                    MovieRepository movieRepository,
                                    QuizService quizService) {
        this.campaignService = campaignService;
        this.analyticsService = analyticsService;
        this.userRepository = userRepository;
        this.movieRepository = movieRepository;
        this.quizService = quizService;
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
            @RequestBody CreateCampaignRequest request,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElseThrow();
            if (request == null || request.getTitle() == null || request.getTitle().isBlank()
                    || request.getCampaignType() == null || request.getCampaignType().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("title and campaignType are required"));
            }

            Campaign campaign = new Campaign();
            campaign.setTitle(request.getTitle());
            campaign.setDescription(request.getDescription());
            try {
                campaign.setCampaignType(CampaignType.valueOf(request.getCampaignType()));
            } catch (IllegalArgumentException e) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Invalid campaignType: " + request.getCampaignType()
                                + ". Valid values: " + java.util.Arrays.toString(CampaignType.values())));
            }
            campaign.setPrizeDescription(request.getPrizeDescription());
            campaign.setImageUrl(request.getImageUrl());
            campaign.setCreatedBy(user);
            campaign.setWinnerCount(request.getWinnerCount() == null ? 1 : request.getWinnerCount());
            campaign.setMaxEntries(request.getMaxEntries());
            campaign.setGeoRestriction(request.getGeoRestriction());

            if (request.getWinnerSelectionMethod() != null && !request.getWinnerSelectionMethod().isEmpty()) {
                try {
                    campaign.setWinnerSelectionMethod(WinnerSelectionMethod.valueOf(request.getWinnerSelectionMethod()));
                } catch (IllegalArgumentException e) {
                    return ResponseEntity.badRequest()
                            .body(ApiResponse.error("Invalid winnerSelectionMethod: " + request.getWinnerSelectionMethod()
                                    + ". Valid values: " + java.util.Arrays.toString(WinnerSelectionMethod.values())));
                }
            }

            if (request.getMovieId() != null) {
                movieRepository.findById(request.getMovieId()).ifPresent(campaign::setMovie);
            }

            if (request.getStartDate() != null && !request.getStartDate().isEmpty()) {
                try { campaign.setStartDate(LocalDateTime.parse(request.getStartDate())); } catch (DateTimeParseException ignored) {}
            }
            if (request.getEndDate() != null && !request.getEndDate().isEmpty()) {
                try { campaign.setEndDate(LocalDateTime.parse(request.getEndDate())); } catch (DateTimeParseException ignored) {}
            }

            List<EntryActionType> actions = new ArrayList<>();
            if (request.getEntryActions() != null) {
                for (String a : request.getEntryActions()) {
                    try { actions.add(EntryActionType.valueOf(a)); } catch (IllegalArgumentException ignored) {}
                }
            }

            Campaign created = campaignService.createCampaign(campaign, actions);

            // P2b: optional quiz questions supplied with the create call.
            if (request.getQuestions() != null && !request.getQuestions().isEmpty()) {
                quizService.addQuestions(created.getId(), request.getQuestions());
            }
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

    /**
     * JSON body for POST /api/v1/b2b/campaigns (Phase 2, WS3). Same
     * @RequestParam → JSON fix as the other B2B mutations: the Next.js
     * create form sends JSON. Field names match the old form fields, so
     * the Thymeleaf create form's data maps one-to-one.
     */
    public static class CreateCampaignRequest {
        private String title;
        private String description;
        private String campaignType;
        private String prizeDescription;
        private String imageUrl;
        private Long movieId;
        private String winnerSelectionMethod;
        private Integer winnerCount;
        private Integer maxEntries;
        private String geoRestriction;
        private String startDate;
        private String endDate;
        private List<String> entryActions;
        /** P2b: optional quiz questions supplied with the create call. */
        private List<QuizQuestionForm> questions;

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }
        public String getDescription() { return description; }
        public void setDescription(String description) { this.description = description; }
        public String getCampaignType() { return campaignType; }
        public void setCampaignType(String campaignType) { this.campaignType = campaignType; }
        public String getPrizeDescription() { return prizeDescription; }
        public void setPrizeDescription(String prizeDescription) { this.prizeDescription = prizeDescription; }
        public String getImageUrl() { return imageUrl; }
        public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getWinnerSelectionMethod() { return winnerSelectionMethod; }
        public void setWinnerSelectionMethod(String winnerSelectionMethod) { this.winnerSelectionMethod = winnerSelectionMethod; }
        public Integer getWinnerCount() { return winnerCount; }
        public void setWinnerCount(Integer winnerCount) { this.winnerCount = winnerCount; }
        public Integer getMaxEntries() { return maxEntries; }
        public void setMaxEntries(Integer maxEntries) { this.maxEntries = maxEntries; }
        public String getGeoRestriction() { return geoRestriction; }
        public void setGeoRestriction(String geoRestriction) { this.geoRestriction = geoRestriction; }
        public String getStartDate() { return startDate; }
        public void setStartDate(String startDate) { this.startDate = startDate; }
        public String getEndDate() { return endDate; }
        public void setEndDate(String endDate) { this.endDate = endDate; }
        public List<String> getEntryActions() { return entryActions; }
        public void setEntryActions(List<String> entryActions) { this.entryActions = entryActions; }
        public List<QuizQuestionForm> getQuestions() { return questions; }
        public void setQuestions(List<QuizQuestionForm> questions) { this.questions = questions; }
    }
}
