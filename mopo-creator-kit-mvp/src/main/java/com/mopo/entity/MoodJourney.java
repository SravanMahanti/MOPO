package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Stores AI-generated or heuristic mood journey recommendations for fans.
 * Each journey contains a curated list of 3-5 films with emotional roles and explanations.
 */
@Entity
public class MoodJourney {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, length = 1000)
    private String moodDescription;

    @Column(columnDefinition = "TEXT")
    private String journeyJson;

    @Column(nullable = false)
    private Integer filmCount;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    public MoodJourney() {
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getMoodDescription() {
        return moodDescription;
    }

    public void setMoodDescription(String moodDescription) {
        this.moodDescription = moodDescription;
    }

    public String getJourneyJson() {
        return journeyJson;
    }

    public void setJourneyJson(String journeyJson) {
        this.journeyJson = journeyJson;
    }

    public Integer getFilmCount() {
        return filmCount;
    }

    public void setFilmCount(Integer filmCount) {
        this.filmCount = filmCount;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
