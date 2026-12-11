package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One sampled YouTube comment. Raw text is retention-bound (30-day refresh/delete per YouTube policy): retentionExpiresAt + RetentionPurgeService null the text; aggregates/classifications live in separate tables so the purge never cascades.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_comment_sample")
public class BuzzCommentSample {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "source_video_id", nullable = false)
    private Long sourceVideoId;
    @Column(name = "youtube_comment_id", length = 128, nullable = false)
    private String youtubeCommentId;
    @Column(name = "author_display_name", length = 255)
    private String authorDisplayName;
    @Column(name = "text_content", length = 4000)
    private String textContent;
    @Column(name = "like_count")
    private Long likeCount;
    @Column(name = "published_at")
    private LocalDateTime publishedAt;
    @Column(name = "sample_order", length = 16)
    private String sampleOrder;
    @Column(name = "text_hash", length = 64)
    private String textHash;
    @Column(name = "is_duplicate", nullable = false)
    private Boolean duplicate;
    @Column(name = "retention_expires_at", nullable = false)
    private LocalDateTime retentionExpiresAt;
    @Column(name = "text_purged", nullable = false)
    private Boolean textPurged;
    @Column(name = "api_method", length = 64)
    private String apiMethod;
    @Column(name = "fetched_at", nullable = false)
    private LocalDateTime fetchedAt;
    @Column(name = "quota_cost")
    private Integer quotaCost;
    @Column(name = "retention_class", length = 32, nullable = false)
    private String retentionClass;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzCommentSample() {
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
    public Long getSourceVideoId() { return sourceVideoId; }
    public void setSourceVideoId(Long sourceVideoId) { this.sourceVideoId = sourceVideoId; }
    public String getYoutubeCommentId() { return youtubeCommentId; }
    public void setYoutubeCommentId(String youtubeCommentId) { this.youtubeCommentId = youtubeCommentId; }
    public String getAuthorDisplayName() { return authorDisplayName; }
    public void setAuthorDisplayName(String authorDisplayName) { this.authorDisplayName = authorDisplayName; }
    public String getTextContent() { return textContent; }
    public void setTextContent(String textContent) { this.textContent = textContent; }
    public Long getLikeCount() { return likeCount; }
    public void setLikeCount(Long likeCount) { this.likeCount = likeCount; }
    public LocalDateTime getPublishedAt() { return publishedAt; }
    public void setPublishedAt(LocalDateTime publishedAt) { this.publishedAt = publishedAt; }
    public String getSampleOrder() { return sampleOrder; }
    public void setSampleOrder(String sampleOrder) { this.sampleOrder = sampleOrder; }
    public String getTextHash() { return textHash; }
    public void setTextHash(String textHash) { this.textHash = textHash; }
    public Boolean getDuplicate() { return duplicate; }
    public void setDuplicate(Boolean duplicate) { this.duplicate = duplicate; }
    public LocalDateTime getRetentionExpiresAt() { return retentionExpiresAt; }
    public void setRetentionExpiresAt(LocalDateTime retentionExpiresAt) { this.retentionExpiresAt = retentionExpiresAt; }
    public Boolean getTextPurged() { return textPurged; }
    public void setTextPurged(Boolean textPurged) { this.textPurged = textPurged; }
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
