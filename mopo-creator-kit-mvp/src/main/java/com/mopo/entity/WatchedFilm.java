package com.mopo.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * A film a B2B user has registered for piracy monitoring (PiracyWatch v1).
 *
 * <p>The fingerprint is what the web search is built from: the canonical
 * title plus alternate titles (other-language / transliterated titles),
 * language, release date, runtime and the TMDB / IMDb identifiers when known.
 * This is deliberately separate from {@link Movie} (the TMDB catalogue row):
 * a studio registers the film it owns, with the titles pirates actually use,
 * without needing a TMDB import first. A {@link Movie} link is not required;
 * {@code tmdbId} is only a fingerprint field.</p>
 */
@Entity
public class WatchedFilm {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(nullable = false)
    private String title;

    /** Alternate / transliterated titles pirates may use in links. */
    @ElementCollection
    @CollectionTable(name = "watched_film_alt_title", joinColumns = @JoinColumn(name = "film_id"))
    @Column(name = "alt_title", nullable = false)
    private List<String> alternateTitles = new ArrayList<>();

    private String language;

    private LocalDate releaseDate;

    private Integer runtimeMinutes;

    private Integer tmdbId;

    private String imdbId;

    @Column(nullable = false)
    private boolean active = true;

    private LocalDateTime lastCheckedAt;

    @Column(nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public WatchedFilm() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getOwner() {
        return owner;
    }

    public void setOwner(User owner) {
        this.owner = owner;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public List<String> getAlternateTitles() {
        return alternateTitles;
    }

    public void setAlternateTitles(List<String> alternateTitles) {
        this.alternateTitles = alternateTitles != null ? alternateTitles : new ArrayList<>();
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public Integer getRuntimeMinutes() {
        return runtimeMinutes;
    }

    public void setRuntimeMinutes(Integer runtimeMinutes) {
        this.runtimeMinutes = runtimeMinutes;
    }

    public Integer getTmdbId() {
        return tmdbId;
    }

    public void setTmdbId(Integer tmdbId) {
        this.tmdbId = tmdbId;
    }

    public String getImdbId() {
        return imdbId;
    }

    public void setImdbId(String imdbId) {
        this.imdbId = imdbId;
    }

    public boolean isActive() {
        return active;
    }

    public void setActive(boolean active) {
        this.active = active;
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
