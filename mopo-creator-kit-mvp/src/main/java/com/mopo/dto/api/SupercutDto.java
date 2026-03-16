package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.Supercut;
import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class SupercutDto {
    private Long id;
    private String title;
    private String sourceVideoUrl;
    private String processedVideoUrl;
    private Integer startTimeSeconds;
    private Integer endTimeSeconds;
    private Integer durationSeconds;
    private String status;
    private String errorMessage;
    private LocalDateTime createdAt;
    private LocalDateTime publishedAt;
    private Long promotionId;
    private String promotionTitle;

    public static SupercutDto from(Supercut supercut) {
        SupercutDto dto = new SupercutDto();
        dto.id = supercut.getId();
        dto.title = supercut.getTitle();
        dto.sourceVideoUrl = supercut.getSourceVideoUrl();
        dto.processedVideoUrl = supercut.getProcessedVideoUrl();
        dto.startTimeSeconds = supercut.getStartTimeSeconds();
        dto.endTimeSeconds = supercut.getEndTimeSeconds();
        dto.durationSeconds = supercut.getDurationSeconds();
        dto.status = supercut.getStatus() != null ? supercut.getStatus().name() : null;
        dto.errorMessage = supercut.getErrorMessage();
        dto.createdAt = supercut.getCreatedAt();
        dto.publishedAt = supercut.getPublishedAt();
        if (supercut.getPromotion() != null) {
            dto.promotionId = supercut.getPromotion().getId();
            dto.promotionTitle = supercut.getPromotion().getTitle();
        }
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getSourceVideoUrl() { return sourceVideoUrl; }
    public void setSourceVideoUrl(String sourceVideoUrl) { this.sourceVideoUrl = sourceVideoUrl; }
    public String getProcessedVideoUrl() { return processedVideoUrl; }
    public void setProcessedVideoUrl(String processedVideoUrl) { this.processedVideoUrl = processedVideoUrl; }
    public Integer getStartTimeSeconds() { return startTimeSeconds; }
    public void setStartTimeSeconds(Integer startTimeSeconds) { this.startTimeSeconds = startTimeSeconds; }
    public Integer getEndTimeSeconds() { return endTimeSeconds; }
    public void setEndTimeSeconds(Integer endTimeSeconds) { this.endTimeSeconds = endTimeSeconds; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getErrorMessage() { return errorMessage; }
    public void setErrorMessage(String errorMessage) { this.errorMessage = errorMessage; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public Long getPromotionId() { return promotionId; }
    public void setPromotionId(Long promotionId) { this.promotionId = promotionId; }
    public String getPromotionTitle() { return promotionTitle; }
    public void setPromotionTitle(String promotionTitle) { this.promotionTitle = promotionTitle; }
}
