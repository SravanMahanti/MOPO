package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * A threshold alert with its cause, e.g. sentiment drop >=8pts day/day at n>=500.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_alert")
public class BuzzAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "tracked_movie_id", nullable = false)
    private Long trackedMovieId;
    @Column(name = "alert_type", length = 48, nullable = false)
    private String alertType;
    @Column(name = "severity", length = 16, nullable = false)
    private String severity;
    @Column(name = "title", length = 255, nullable = false)
    private String title;
    @Column(name = "detail", length = 2000)
    private String detail;
    @Column(name = "metric_value")
    private Double metricValue;
    @Column(name = "threshold_value")
    private Double thresholdValue;
    @Column(name = "acknowledged", nullable = false)
    private Boolean acknowledged;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzAlert() {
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
    public String getAlertType() { return alertType; }
    public void setAlertType(String alertType) { this.alertType = alertType; }
    public String getSeverity() { return severity; }
    public void setSeverity(String severity) { this.severity = severity; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDetail() { return detail; }
    public void setDetail(String detail) { this.detail = detail; }
    public Double getMetricValue() { return metricValue; }
    public void setMetricValue(Double metricValue) { this.metricValue = metricValue; }
    public Double getThresholdValue() { return thresholdValue; }
    public void setThresholdValue(Double thresholdValue) { this.thresholdValue = thresholdValue; }
    public Boolean getAcknowledged() { return acknowledged; }
    public void setAcknowledged(Boolean acknowledged) { this.acknowledged = acknowledged; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
