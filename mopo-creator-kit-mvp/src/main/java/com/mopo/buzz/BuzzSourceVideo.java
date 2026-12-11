package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A YouTube video candidate for a tracked movie, after the relevance gate.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_source_video")
public class BuzzSourceVideo {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "source_channel_id")
    private Long sourceChannelId;
    @Column(name = "youtube_video_id", length = 32, nullable = false)
    private String youtubeVideoId;
    @Column(name = "youtube_channel_id", length = 64)
    private String youtubeChannelId;
    @Column(name = "title", length = 500)
    private String title;
    @Column(name = "description", length = 4000)
    private String description;
    @Column(name = "channel_title", length = 255)
    private String channelTitle;
    @Column(name = "published_at")
    private LocalDateTime publishedAt;
    @Column(name = "video_kind", length = 32)
    private String videoKind;
    @Column(name = "relevance_status", length = 16, nullable = false)
    private String relevanceStatus;
    @Column(name = "relevance_score")
    private Double relevanceScore;
    @Column(name = "relevance_reason", length = 500)
    private String relevanceReason;
    @Column(name = "discovered_via_query_id")
    private Long discoveredViaQueryId;
    @Column(name = "api_method", length = 64)
    private String apiMethod;
    @Column(name = "fetched_at")
    private LocalDateTime fetchedAt;
    @Column(name = "quota_cost")
    private Integer quotaCost;
    @Column(name = "retention_class", length = 32)
    private String retentionClass;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzSourceVideo() {
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        if (createdAt == null) createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getTrackedMovieId() { return trackedMovieId; }
    public void setTrackedMovieId(Long trackedMovieId) { this.trackedMovieId = trackedMovieId; }
    public Long getSourceChannelId() { return sourceChannelId; }
    public void setSourceChannelId(Long sourceChannelId) { this.sourceChannelId = sourceChannelId; }
    public String getYoutubeVideoId() { return youtubeVideoId; }
    public void setYoutubeVideoId(String youtubeVideoId) { this.youtubeVideoId = youtubeVideoId; }
    public String getYoutubeChannelId() { return youtubeChannelId; }
    public void setYoutubeChannelId(String youtubeChannelId) { this.youtubeChannelId = youtubeChannelId; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getChannelTitle() { return channelTitle; }
    public void setChannelTitle(String channelTitle) { this.channelTitle = channelTitle; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public String getVideoKind() { return videoKind; }
    public void setVideoKind(String videoKind) { this.videoKind = videoKind; }
    public String getRelevanceStatus() { return relevanceStatus; }
    public void setRelevanceStatus(String relevanceStatus) { this.relevanceStatus = relevanceStatus; }
    public Double getRelevanceScore() { return relevanceScore; }
    public void setRelevanceScore(Double relevanceScore) { this.relevanceScore = relevanceScore; }
    public String getRelevanceReason() { return relevanceReason; }
    public void setRelevanceReason(String relevanceReason) { this.relevanceReason = relevanceReason; }
    public Long getDiscoveredViaQueryId() { return discoveredViaQueryId; }
    public void setDiscoveredViaQueryId(Long discoveredViaQueryId) { this.discoveredViaQueryId = discoveredViaQueryId; }
    public String getApiMethod() { return apiMethod; }
    public void setApiMethod(String apiMethod) { this.apiMethod = apiMethod; }
    public LocalDateTime getFetchedAt() { return fetchedAt; }
    public void setFetchedAt(LocalDateTime fetchedAt) { this.fetchedAt = fetchedAt; }
    public Integer getQuotaCost() { return quotaCost; }
    public void setQuotaCost(Integer quotaCost) { this.quotaCost = quotaCost; }
    public String getRetentionClass() { return retentionClass; }
    public void setRetentionClass(String retentionClass) { this.retentionClass = retentionClass; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
