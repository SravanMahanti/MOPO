package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Append-only stats snapshot for velocity math. Never updated in place.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_video_snapshot")
public class BuzzVideoSnapshot {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "source_video_id", nullable = false)
    private Long sourceVideoId;
    @Column(name = "captured_at", nullable = false)
    private LocalDateTime capturedAt;
    @Column(name = "view_count")
    private Long viewCount;
    @Column(name = "like_count")
    private Long likeCount;
    @Column(name = "comment_count")
    private Long commentCount;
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

    public BuzzVideoSnapshot() {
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
    public LocalDateTime getCapturedAt() { return capturedAt; }
    public void setCapturedAt(LocalDateTime capturedAt) { this.capturedAt = capturedAt; }
    public Long getViewCount() { return viewCount; }
    public void setViewCount(Long viewCount) { this.viewCount = viewCount; }
    public Long getLikeCount() { return likeCount; }
    public void setLikeCount(Long likeCount) { this.likeCount = likeCount; }
    public Long getCommentCount() { return commentCount; }
    public void setCommentCount(Long commentCount) { this.commentCount = commentCount; }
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
