package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalDate;

/**
 * Derived daily aggregates, computed in SQL/JPA from classifications + snapshots. Numbers here never come from an LLM. Long retention is gated on YouTube derived-metrics amendment acceptance.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_daily_agg")
public class BuzzDailyAgg {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "agg_date", nullable = false)
    private LocalDate aggDate;
    @Column(name = "sample_n", nullable = false)
    private Integer sampleN;
    @Column(name = "positive_count", nullable = false)
    private Integer positiveCount;
    @Column(name = "negative_count", nullable = false)
    private Integer negativeCount;
    @Column(name = "neutral_count", nullable = false)
    private Integer neutralCount;
    @Column(name = "uncertain_count", nullable = false)
    private Integer uncertainCount;
    @Column(name = "fan_war_count", nullable = false)
    private Integer fanWarCount;
    @Column(name = "spoiler_count", nullable = false)
    private Integer spoilerCount;
    @Column(name = "duplication_rate")
    private Double duplicationRate;
    @Column(name = "total_views")
    private Long totalViews;
    @Column(name = "views_per_hour")
    private Double viewsPerHour;
    @Column(name = "video_count", nullable = false)
    private Integer videoCount;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzDailyAgg() {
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
    public LocalDate getAggDate() { return aggDate; }
    public void setAggDate(LocalDate aggDate) { this.aggDate = aggDate; }
    public Integer getSampleN() { return sampleN; }
    public void setSampleN(Integer sampleN) { this.sampleN = sampleN; }
    public Integer getPositiveCount() { return positiveCount; }
    public void setPositiveCount(Integer positiveCount) { this.positiveCount = positiveCount; }
    public Integer getNegativeCount() { return negativeCount; }
    public void setNegativeCount(Integer negativeCount) { this.negativeCount = negativeCount; }
    public Integer getNeutralCount() { return neutralCount; }
    public void setNeutralCount(Integer neutralCount) { this.neutralCount = neutralCount; }
    public Integer getUncertainCount() { return uncertainCount; }
    public void setUncertainCount(Integer uncertainCount) { this.uncertainCount = uncertainCount; }
    public Integer getFanWarCount() { return fanWarCount; }
    public void setFanWarCount(Integer fanWarCount) { this.fanWarCount = fanWarCount; }
    public Integer getSpoilerCount() { return spoilerCount; }
    public void setSpoilerCount(Integer spoilerCount) { this.spoilerCount = spoilerCount; }
    public Double getDuplicationRate() { return duplicationRate; }
    public void setDuplicationRate(Double duplicationRate) { this.duplicationRate = duplicationRate; }
    public Long getTotalViews() { return totalViews; }
    public void setTotalViews(Long totalViews) { this.totalViews = totalViews; }
    public Double getViewsPerHour() { return viewsPerHour; }
    public void setViewsPerHour(Double viewsPerHour) { this.viewsPerHour = viewsPerHour; }
    public Integer getVideoCount() { return videoCount; }
    public void setVideoCount(Integer videoCount) { this.videoCount = videoCount; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
