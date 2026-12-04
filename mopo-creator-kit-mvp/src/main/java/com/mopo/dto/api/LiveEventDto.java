package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.LiveEvent;
import com.mopo.util.YoutubeKeyExtractor;

import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class LiveEventDto {
    private Long id;
    private Long movieId;
    private String movieTitle;
    private String title;
    private String kind;
    private String platform;
    private String url;
    private String youtubeKey;
    private String venue;
    private LocalDateTime scheduledAt;
    private String status;
    private String replayUrl;
    private Long createdById;
    private String createdByName;
    private LocalDateTime createdAt;

    public static LiveEventDto from(LiveEvent event) {
        LiveEventDto dto = new LiveEventDto();
        dto.id = event.getId();
        if (event.getMovie() != null) {
            dto.movieId = event.getMovie().getId();
            dto.movieTitle = event.getMovie().getTitle();
        }
        dto.title = event.getTitle();
        dto.kind = event.getKind() != null ? event.getKind().name() : null;
        dto.platform = event.getPlatform() != null ? event.getPlatform().name() : null;
        dto.url = event.getUrl();
        dto.youtubeKey = YoutubeKeyExtractor.extract(event.getUrl());
        dto.venue = event.getVenue();
        dto.scheduledAt = event.getScheduledAt();
        dto.status = event.getStatus() != null ? event.getStatus().name() : null;
        dto.replayUrl = event.getReplayUrl();
        if (event.getCreatedBy() != null) {
            dto.createdById = event.getCreatedBy().getId();
            dto.createdByName = event.getCreatedBy().getName();
        }
        dto.createdAt = event.getCreatedAt();
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getKind() { return kind; }
    public void setKind(String kind) { this.kind = kind; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getYoutubeKey() { return youtubeKey; }
    public void setYoutubeKey(String youtubeKey) { this.youtubeKey = youtubeKey; }
    public String getVenue() { return venue; }
    public void setVenue(String venue) { this.venue = venue; }
    public LocalDateTime getScheduledAt() { return scheduledAt; }
    public void setScheduledAt(LocalDateTime scheduledAt) { this.scheduledAt = scheduledAt; }
    public String getStatus() { return status; }
    public void setStatus(String status) { this.status = status; }
    public String getReplayUrl() { return replayUrl; }
    public void setReplayUrl(String replayUrl) { this.replayUrl = replayUrl; }
    public Long getCreatedById() { return createdById; }
    public void setCreatedById(Long createdById) { this.createdById = createdById; }
    public String getCreatedByName() { return createdByName; }
    public void setCreatedByName(String createdByName) { this.createdByName = createdByName; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
