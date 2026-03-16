package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.Promotion;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class PromotionDto {
    private Long id;
    private String title;
    private String description;
    private String imageUrl;
    private String videoUrl;
    private long viewCount;
    private Long ownerId;
    private String ownerName;

    public static PromotionDto from(Promotion promotion) {
        PromotionDto dto = new PromotionDto();
        dto.id = promotion.getId();
        dto.title = promotion.getTitle();
        dto.description = promotion.getDescription();
        dto.imageUrl = promotion.getImageUrl();
        dto.videoUrl = promotion.getVideoUrl();
        dto.viewCount = promotion.getViewCount();
        if (promotion.getOwner() != null) {
            dto.ownerId = promotion.getOwner().getId();
            dto.ownerName = promotion.getOwner().getName();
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
    public String getVideoUrl() { return videoUrl; }
    public void setVideoUrl(String videoUrl) { this.videoUrl = videoUrl; }
    public long getViewCount() { return viewCount; }
    public void setViewCount(long viewCount) { this.viewCount = viewCount; }
    public Long getOwnerId() { return ownerId; }
    public void setOwnerId(Long ownerId) { this.ownerId = ownerId; }
    public String getOwnerName() { return ownerName; }
    public void setOwnerName(String ownerName) { this.ownerName = ownerName; }
}
