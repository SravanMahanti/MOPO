package com.mopo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import java.time.LocalDateTime;

/**
 * One suspected leak of a {@link WatchedFilm}: a URL where the film appears
 * to be available to watch or download without authorisation.
 *
 * <p>{@code confidence} is a 0.0–1.0 heuristic score from the web-search
 * signals (Telegram link, download/watch keywords, "HD print", …) — it is
 * not an AI verdict and not proof of infringement. A finding starts
 * {@link LeakFindingStatus#NEW}; only a human review moves it to CONFIRMED,
 * FALSE_POSITIVE or REMOVED. Findings are deduplicated by normalised URL
 * per film (see {@code PiracyWatchService}).</p>
 */
@Entity
public class LeakFinding {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "film_id", nullable = false)
    private WatchedFilm film;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeakSource source;

    /** The URL where the leak was seen. */
    @Column(nullable = false, length = 2000)
    private String sourceUrl;

    /** Display name / domain of the source, e.g. "t.me" or "example-leaks.com". */
    private String sourceName;

    /** Page title from the search result, or the reporter's title for manual entries. */
    @Column(length = 1000)
    private String title;

    /** Search-result snippet, or the reporter's notes for manual entries. */
    @Column(length = 2000)
    private String snippet;

    /** Heuristic 0.0–1.0 score; null for manual entries without a supplied score. */
    private Double confidence;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private LeakFindingStatus status = LeakFindingStatus.NEW;

    @Column(nullable = false)
    private LocalDateTime detectedAt = LocalDateTime.now();

    private LocalDateTime reviewedAt;

    public LeakFinding() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public WatchedFilm getFilm() {
        return film;
    }

    public void setFilm(WatchedFilm film) {
        this.film = film;
    }

    public LeakSource getSource() {
        return source;
    }

    public void setSource(LeakSource source) {
        this.source = source;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public String getSourceName() {
        return sourceName;
    }

    public void setSourceName(String sourceName) {
        this.sourceName = sourceName;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getSnippet() {
        return snippet;
    }

    public void setSnippet(String snippet) {
        this.snippet = snippet;
    }

    public Double getConfidence() {
        return confidence;
    }

    public void setConfidence(Double confidence) {
        this.confidence = confidence;
    }

    public LeakFindingStatus getStatus() {
        return status;
    }

    public void setStatus(LeakFindingStatus status) {
        this.status = status;
    }

    public LocalDateTime getDetectedAt() {
        return detectedAt;
    }

    public void setDetectedAt(LocalDateTime detectedAt) {
        this.detectedAt = detectedAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public void setReviewedAt(LocalDateTime reviewedAt) {
        this.reviewedAt = reviewedAt;
    }
}
