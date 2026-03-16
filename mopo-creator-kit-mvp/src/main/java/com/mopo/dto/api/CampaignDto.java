package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.Campaign;
import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class CampaignDto {
    private Long id;
    private String title;
    private String description;
    private String imageUrl;
    private String campaignType;
    private String status;
    private String prizeDescription;
    private String winnerSelectionMethod;
    private Integer winnerCount;
    private Integer maxEntries;
    private String geoRestriction;
    private LocalDateTime startDate;
    private LocalDateTime endDate;
    private LocalDateTime createdAt;
    private String movieTitle;
    private Long movieId;
    private String createdByName;
    private Integer totalEntries;
    private Integer uniqueParticipants;

    public static CampaignDto from(Campaign campaign) {
        CampaignDto dto = new CampaignDto();
        dto.id = campaign.getId();
        dto.title = campaign.getTitle();
        dto.description = campaign.getDescription();
        dto.imageUrl = campaign.getImageUrl();
        dto.campaignType = campaign.getCampaignType() != null ? campaign.getCampaignType().name() : null;
        dto.status = campaign.getStatus() != null ? campaign.getStatus().name() : null;
        dto.prizeDescription = campaign.getPrizeDescription();
        dto.winnerSelectionMethod = campaign.getWinnerSelectionMethod() != null ? campaign.getWinnerSelectionMethod().name() : null;
        dto.winnerCount = campaign.getWinnerCount();
        dto.maxEntries = campaign.getMaxEntries();
        dto.geoRestriction = campaign.getGeoRestriction();
        dto.startDate = campaign.getStartDate();
        dto.endDate = campaign.getEndDate();
        dto.createdAt = campaign.getCreatedAt();
        if (campaign.getMovie() != null) {
            dto.movieTitle = campaign.getMovie().getTitle();
            dto.movieId = campaign.getMovie().getId();
        }
        if (campaign.getCreatedBy() != null) {
            dto.createdByName = campaign.getCreatedBy().getName();
        }
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getImageUrl() { return imageUrl; }
    public void setImageUrl(String imageUrl) { this.imageUrl = imageUrl; }
    public String getCampaignType() { return campaignType; }
    public void setCampaignType(String campaignType) { this.campaignType = campaignType; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getPrizeDescription() { return prizeDescription; }
    public void setPrizeDescription(String prizeDescription) { this.prizeDescription = prizeDescription; }
    public String getWinnerSelectionMethod() { return winnerSelectionMethod; }
    public void setWinnerSelectionMethod(String method) { this.winnerSelectionMethod = method; }
    public Integer getWinnerCount() { return winnerCount; }
    public void setWinnerCount(Integer winnerCount) { this.winnerCount = winnerCount; }
    public Integer getMaxEntries() { return maxEntries; }
    public void setMaxEntries(Integer maxEntries) { this.maxEntries = maxEntries; }
    public String getGeoRestriction() { return geoRestriction; }
    public void setGeoRestriction(String geoRestriction) { this.geoRestriction = geoRestriction; }
    public LocalDateTime getStartDate() { return startDate; }
    public void setStartDate(LocalDateTime startDate) { this.startDate = startDate; }
    public LocalDateTime getEndDate() { return endDate; }
    public void setEndDate(LocalDateTime endDate) { this.endDate = endDate; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getCreatedByName() { return createdByName; }
    public void setCreatedByName(String createdByName) { this.createdByName = createdByName; }
    public Integer getTotalEntries() { return totalEntries; }
    public void setTotalEntries(Integer totalEntries) { this.totalEntries = totalEntries; }
    public Integer getUniqueParticipants() { return uniqueParticipants; }
    public void setUniqueParticipants(Integer uniqueParticipants) { this.uniqueParticipants = uniqueParticipants; }
}
