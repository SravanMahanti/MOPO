package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class ClipSuggestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(length = 500)
    private String sourceVideoUrl;

    @Column(nullable = false)
    private Integer startTimeSeconds;

    @Column(nullable = false)
    private Integer endTimeSeconds;

    @Column(nullable = false)
    private Integer durationSeconds;

    private String title;

    @Column(length = 2000)
    private String description;

    @Column(columnDefinition = "TEXT")
    private String transcript;

    private Double confidenceScore;

    @Column(length = 50)
    private String clipType;

    @ManyToOne
    @JoinColumn(name = "promotion_id")
    private Promotion promotion;

    private LocalDateTime suggestedAt;

    public ClipSuggestion() {
        this.suggestedAt = LocalDateTime.now();
    }

    public ClipSuggestion(String sourceVideoUrl, Integer startTimeSeconds, Integer endTimeSeconds,
                           String title, String description, String transcript,
                           Double confidenceScore, String clipType) {
        this.sourceVideoUrl = sourceVideoUrl;
        this.startTimeSeconds = startTimeSeconds;
        this.endTimeSeconds = endTimeSeconds;
        this.durationSeconds = endTimeSeconds - startTimeSeconds;
        this.title = title;
        this.description = description;
        this.transcript = transcript;
        this.confidenceScore = confidenceScore;
        this.clipType = clipType;
        this.suggestedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getSourceVideoUrl() { return sourceVideoUrl; }
    public void setSourceVideoUrl(String sourceVideoUrl) { this.sourceVideoUrl = sourceVideoUrl; }

    public Integer getStartTimeSeconds() { return startTimeSeconds; }
    public void setStartTimeSeconds(Integer startTimeSeconds) { this.startTimeSeconds = startTimeSeconds; }

    public Integer getEndTimeSeconds() { return endTimeSeconds; }
    public void setEndTimeSeconds(Integer endTimeSeconds) { this.endTimeSeconds = endTimeSeconds; }

    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getTranscript() { return transcript; }
    public void setTranscript(String transcript) { this.transcript = transcript; }

    public Double getConfidenceScore() { return confidenceScore; }
    public void setConfidenceScore(Double confidenceScore) { this.confidenceScore = confidenceScore; }

    public String getClipType() { return clipType; }
    public void setClipType(String clipType) { this.clipType = clipType; }

    public Promotion getPromotion() { return promotion; }
    public void setPromotion(Promotion promotion) { this.promotion = promotion; }

    public LocalDateTime getSuggestedAt() { return suggestedAt; }
    public void setSuggestedAt(LocalDateTime suggestedAt) { this.suggestedAt = suggestedAt; }

    public String getFormattedTimeRange() {
        return formatTime(startTimeSeconds) + " - " + formatTime(endTimeSeconds);
    }

    private String formatTime(int seconds) {
        int m = seconds / 60;
        int s = seconds % 60;
        return String.format("%d:%02d", m, s);
    }
}
