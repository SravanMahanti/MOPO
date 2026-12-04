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
    private Long movieId;
    private String movieTitle;
    private String type;
    private boolean published;

    public static PromotionDto from(Promotion promotion) {
        PromotionDto dto = new PromotionDto();
        dto.id = promotion.getId();
        dto.title = promotion.getTitle();
        dto.description = promotion.getDescription();
        dto.imageUrl = promotion.getImageUrl();
        dto.videoUrl = promotion.getVideoUrl();
        dto.viewCount = promotion.getViewCount();
        dto.published = promotion.isPublished();
        if (promotion.getType() != null) {
            dto.type = promotion.getType().name();
        }
        if (promotion.getMovie() != null) {
            dto.movieId = promotion.getMovie().getId();
            dto.movieTitle = promotion.getMovie().getTitle();
        }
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
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public boolean isPublished() { return published; }
    public void setPublished(boolean published) { this.published = published; }
}
