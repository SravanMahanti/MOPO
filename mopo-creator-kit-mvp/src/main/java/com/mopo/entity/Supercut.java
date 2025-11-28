package com.mopo.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import java.time.LocalDateTime;

@Entity
public class Supercut {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    private String title;
    private String sourceVideoUrl;
    private String processedVideoUrl;
    private Integer startTimeSeconds;
    private Integer endTimeSeconds;
    private Integer durationSeconds;
    
    @Enumerated(EnumType.STRING)
    private SupercutStatus status;
    
    private String errorMessage;
    private String instagramPostId;
    private LocalDateTime createdAt;
    private LocalDateTime publishedAt;
    
    @ManyToOne
    @JoinColumn(name = "promotion_id")
    private Promotion promotion;

    public Supercut() {
        this.createdAt = LocalDateTime.now();
        this.status = SupercutStatus.PENDING;
    }

    public Supercut(String title, String sourceVideoUrl, Integer startTimeSeconds, Integer endTimeSeconds) {
        this.title = title;
        this.sourceVideoUrl = sourceVideoUrl;
        this.startTimeSeconds = startTimeSeconds;
        this.endTimeSeconds = endTimeSeconds;
        this.durationSeconds = endTimeSeconds - startTimeSeconds;
        this.createdAt = LocalDateTime.now();
        this.status = SupercutStatus.PENDING;
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSourceVideoUrl() {
        return sourceVideoUrl;
    }

    public void setSourceVideoUrl(String sourceVideoUrl) {
        this.sourceVideoUrl = sourceVideoUrl;
    }

    public String getProcessedVideoUrl() {
        return processedVideoUrl;
    }

    public void setProcessedVideoUrl(String processedVideoUrl) {
        this.processedVideoUrl = processedVideoUrl;
    }

    public Integer getStartTimeSeconds() {
        return startTimeSeconds;
    }

    public void setStartTimeSeconds(Integer startTimeSeconds) {
        this.startTimeSeconds = startTimeSeconds;
    }

    public Integer getEndTimeSeconds() {
        return endTimeSeconds;
    }

    public void setEndTimeSeconds(Integer endTimeSeconds) {
        this.endTimeSeconds = endTimeSeconds;
    }

    public Integer getDurationSeconds() {
        return durationSeconds;
    }

    public void setDurationSeconds(Integer durationSeconds) {
        this.durationSeconds = durationSeconds;
    }

    public SupercutStatus getStatus() {
        return status;
    }

    public void setStatus(SupercutStatus status) {
        this.status = status;
    }

    public String getErrorMessage() {
        return errorMessage;
    }

    public void setErrorMessage(String errorMessage) {
        this.errorMessage = errorMessage;
    }

    public String getInstagramPostId() {
        return instagramPostId;
    }

    public void setInstagramPostId(String instagramPostId) {
        this.instagramPostId = instagramPostId;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getPublishedAt() {
        return publishedAt;
    }

    public void setPublishedAt(LocalDateTime publishedAt) {
        this.publishedAt = publishedAt;
    }

    public Promotion getPromotion() {
        return promotion;
    }

    public void setPromotion(Promotion promotion) {
        this.promotion = promotion;
    }
}
