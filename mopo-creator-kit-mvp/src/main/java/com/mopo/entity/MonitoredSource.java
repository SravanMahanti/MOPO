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
 * One place PiracyWatch looks for leaks of a {@link WatchedFilm}.
 *
 * <p>Two kinds exist in v1:</p>
 * <ul>
 *   <li>WEB_SEARCH — identifier is a search-query template (the film title is
 *       substituted at scan time). One is created automatically when a film is
 *       registered; it drives the SerpAPI scan.</li>
 *   <li>TELEGRAM_CHANNEL — identifier is a public {@code https://t.me/<name>}
 *       channel URL supplied by the film's owner. v1 only stores the channel:
 *       no Telegram API credential exists in the repo and nothing logs in to,
 *       joins, or reads any channel. The watcher reports the source as
 *       "not yet checkable" until credentials are provided (see
 *       {@code PublicTelegramChannelWatcher}).</li>
 * </ul>
 */
@Entity
public class MonitoredSource {

    public enum SourceType {
        WEB_SEARCH,
        TELEGRAM_CHANNEL
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "film_id", nullable = false)
    private WatchedFilm film;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private SourceType sourceType;

    /** WEB_SEARCH: query template; TELEGRAM_CHANNEL: public t.me channel URL. */
    @Column(nullable = false, length = 1000)
    private String identifier;

    @Column(nullable = false)
    private boolean enabled = true;

    private LocalDateTime lastCheckedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public MonitoredSource() {
    }

    public MonitoredSource(WatchedFilm film, SourceType sourceType, String identifier) {
        this.film = film;
        this.sourceType = sourceType;
        this.identifier = identifier;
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

    public SourceType getSourceType() {
        return sourceType;
    }

    public void setSourceType(SourceType sourceType) {
        this.sourceType = sourceType;
    }

    public String getIdentifier() {
        return identifier;
    }

    public void setIdentifier(String identifier) {
        this.identifier = identifier;
    }

    public boolean isEnabled() {
        return enabled;
    }

    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    public LocalDateTime getLastCheckedAt() {
        return lastCheckedAt;
    }

    public void setLastCheckedAt(LocalDateTime lastCheckedAt) {
        this.lastCheckedAt = lastCheckedAt;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
