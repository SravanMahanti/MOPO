package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.ValuationService;
import com.mopo.service.DealGraderService;
import com.mopo.service.AiValuationService;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.util.List;
import java.util.stream.Collectors;

@Controller
@RequestMapping("/b2b/valuation")
public class ValuationController {

    @Autowired
    private ValuationService valuationService;

    @Autowired
    private DealGraderService dealGraderService;

    @Autowired
    private AiValuationService aiValuationService;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private FilmMetadataRepository filmMetadataRepository;

    @Autowired
    private DealOfferRepository dealOfferRepository;

    @Autowired
    private ValuationResultRepository valuationResultRepository;

    /**
     * Show valuation dashboard
     */
    @GetMapping
    public String valuationDashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        return "b2b/valuation/dashboard";
    }

    /**
     * Calculate valuation (POST)
     */
    @PostMapping("/calculate")
    @ResponseBody
    public ValuationResponse calculateValuation(
            @RequestParam(required = false) Long movieId,
            @RequestParam String genre,
            @RequestParam Integer runtimeMinutes,
            @RequestParam(required = false) Integer releaseYear,
            @RequestParam(required = false) String imdbId) {
        
        try {
            if (movieId == null) {
                movieId = 1L;
            }

            List<ValuationResult> results = valuationService.calculateValuation(
                    movieId, genre, runtimeMinutes, releaseYear, imdbId);

            List<ValuationResultDTO> resultDTOs = results.stream()
                    .map(this::convertToDTO)
                    .collect(Collectors.toList());

            String aiSummary = aiValuationService.generateValuationSummary(
                    results, genre, runtimeMinutes, releaseYear);

            ValuationResponse response = new ValuationResponse(true, "Valuation calculated successfully", resultDTOs);
            response.setAiSummary(aiSummary);
            response.setAiEnabled(aiValuationService.isAiEnabled());
            return response;
        } catch (Exception e) {
            e.printStackTrace();
            return new ValuationResponse(false, "Error: " + e.getMessage(), List.of());
        }
    }

    private ValuationResultDTO convertToDTO(ValuationResult result) {
        ValuationResultDTO dto = new ValuationResultDTO();
        dto.setId(result.getId());
        dto.setPlatform(result.getPlatform());
        dto.setValuationType(result.getValuationType());
        dto.setMinValue(result.getMinValue());
        dto.setMaxValue(result.getMaxValue());
        dto.setCurrency(result.getCurrency());
        dto.setTerritory(result.getTerritory());
        dto.setConfidenceScore(result.getConfidenceScore());
        dto.setPeriod(result.getPeriod());
        dto.setEstimatedViews(result.getEstimatedViews());
        dto.setFastChannelSuitability(result.getFastChannelSuitability());
        if (result.getFilmMetadata() != null) {
            dto.setFilmMetadataId(result.getFilmMetadata().getId());
        }
        return dto;
    }

    /**
     * Get valuation results (AJAX)
     */
    @GetMapping("/results")
    @ResponseBody
    public ValuationResponse getResults(@RequestParam Long movieId) {
        List<ValuationResult> results = valuationService.getValuations(movieId);
        List<ValuationResultDTO> resultDTOs = results.stream()
                .map(this::convertToDTO)
                .collect(Collectors.toList());
        return new ValuationResponse(true, "Results retrieved", resultDTOs);
    }

    /**
     * Grade a deal offer with AI-powered analysis
     */
    @PostMapping("/grade-deal")
    @ResponseBody
    public DealGradeResponse gradeDeal(
            Authentication authentication,
            @RequestParam Long filmMetadataId,
            @RequestParam String platform,
            @RequestParam BigDecimal offerAmount,
            @RequestParam Integer termYears,
            @RequestParam String territory) {
        
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) {
            return new DealGradeResponse(false, "User not found", null);
        }

        FilmMetadata metadata = filmMetadataRepository.findById(filmMetadataId).orElse(null);
        if (metadata == null) {
            return new DealGradeResponse(false, "Film not found", null);
        }

        DealOffer deal = dealGraderService.gradeDeal(
                user, metadata, platform, offerAmount, termYears, territory);

        String description = dealGraderService.getGradeDescription(deal.getDealGrade());
        String color = dealGraderService.getGradeColor(deal.getDealGrade());

        List<ValuationResult> valuations = valuationResultRepository.findByFilmMetadata(metadata);

        String genre = metadata.getMovie() != null ? metadata.getMovie().getGenre() : null;
        Integer runtime = metadata.getMovie() != null ? metadata.getMovie().getRuntimeMinutes() : null;
        Integer releaseYear = metadata.getMovie() != null && metadata.getMovie().getReleaseDate() != null
                ? metadata.getMovie().getReleaseDate().getYear() : null;

        String aiInsights = aiValuationService.analyzeDeal(deal, valuations, genre, runtime, releaseYear);
        deal.setAiInsights(aiInsights);
        dealOfferRepository.save(deal);

        DealGradeResponse response = new DealGradeResponse(true, "Deal graded", deal, description, color);
        response.setAiInsights(aiInsights);
        response.setAiEnabled(aiValuationService.isAiEnabled());
        return response;
    }

    /**
     * Get user's deal history
     */
    @GetMapping("/deals")
    @ResponseBody
    public List<DealOffer> getUserDeals(Authentication authentication) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (user == null) return List.of();
        return dealOfferRepository.findByUserOrderByCreatedAtDesc(user);
    }

    // Response DTOs
    public static class ValuationResponse {
        private boolean success;
        private String message;
        private List<ValuationResultDTO> results;
        private String aiSummary;
        private boolean aiEnabled;

        public ValuationResponse(boolean success, String message, List<ValuationResultDTO> results) {
            this.success = success;
            this.message = message;
            this.results = results;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public List<ValuationResultDTO> getResults() { return results; }
        public String getAiSummary() { return aiSummary; }
        public void setAiSummary(String aiSummary) { this.aiSummary = aiSummary; }
        public boolean isAiEnabled() { return aiEnabled; }
        public void setAiEnabled(boolean aiEnabled) { this.aiEnabled = aiEnabled; }
    }

    // DTO to avoid circular references in JSON
    public static class ValuationResultDTO {
        private Long id;
        private Long filmMetadataId;
        private String platform;
        private String valuationType;
        private java.math.BigDecimal minValue;
        private java.math.BigDecimal maxValue;
        private String currency;
        private String territory;
        private java.math.BigDecimal confidenceScore;
        private String period;
        private Long estimatedViews;
        private String fastChannelSuitability;

        // Getters and Setters
        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public Long getFilmMetadataId() { return filmMetadataId; }
        public void setFilmMetadataId(Long filmMetadataId) { this.filmMetadataId = filmMetadataId; }
        public String getPlatform() { return platform; }
        public void setPlatform(String platform) { this.platform = platform; }
        public String getValuationType() { return valuationType; }
        public void setValuationType(String valuationType) { this.valuationType = valuationType; }
        public java.math.BigDecimal getMinValue() { return minValue; }
        public void setMinValue(java.math.BigDecimal minValue) { this.minValue = minValue; }
        public java.math.BigDecimal getMaxValue() { return maxValue; }
        public void setMaxValue(java.math.BigDecimal maxValue) { this.maxValue = maxValue; }
        public String getCurrency() { return currency; }
        public void setCurrency(String currency) { this.currency = currency; }
        public String getTerritory() { return territory; }
        public void setTerritory(String territory) { this.territory = territory; }
        public java.math.BigDecimal getConfidenceScore() { return confidenceScore; }
        public void setConfidenceScore(java.math.BigDecimal confidenceScore) { this.confidenceScore = confidenceScore; }
        public String getPeriod() { return period; }
        public void setPeriod(String period) { this.period = period; }
        public Long getEstimatedViews() { return estimatedViews; }
        public void setEstimatedViews(Long estimatedViews) { this.estimatedViews = estimatedViews; }
        public String getFastChannelSuitability() { return fastChannelSuitability; }
        public void setFastChannelSuitability(String fastChannelSuitability) { this.fastChannelSuitability = fastChannelSuitability; }
    }

    public static class DealGradeResponse {
        private boolean success;
        private String message;
        private DealOffer deal;
        private String gradeDescription;
        private String gradeColor;
        private String aiInsights;
        private boolean aiEnabled;

        public DealGradeResponse(boolean success, String message, DealOffer deal) {
            this.success = success;
            this.message = message;
            this.deal = deal;
        }

        public DealGradeResponse(boolean success, String message, DealOffer deal, 
                                String gradeDescription, String gradeColor) {
            this.success = success;
            this.message = message;
            this.deal = deal;
            this.gradeDescription = gradeDescription;
            this.gradeColor = gradeColor;
        }

        public boolean isSuccess() { return success; }
        public String getMessage() { return message; }
        public DealOffer getDeal() { return deal; }
        public String getGradeDescription() { return gradeDescription; }
        public String getGradeColor() { return gradeColor; }
        public String getAiInsights() { return aiInsights; }
        public void setAiInsights(String aiInsights) { this.aiInsights = aiInsights; }
        public boolean isAiEnabled() { return aiEnabled; }
        public void setAiEnabled(boolean aiEnabled) { this.aiEnabled = aiEnabled; }
    }
}

