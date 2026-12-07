package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * One title premiering on one streaming platform on one date — the raw
 * material for the "OTT Releases This Week" page (/ott-releases).
 *
 * <p>Rows are curated, not scraped: the seed lives in Flyway migration
 * V44 (week of 30 Nov – 6 Dec 2026, verified against 123Telugu,
 * Hyderabad Mail and TeluguSwag) and each week's titles are added by a
 * new migration (see the V44 header comment). The backend merges these
 * rows with live TMDB digital-release results at read time; TMDB rows
 * are never written here. A title on two platforms is two rows.</p>
 *
 * <p>Matching to the movie catalog happens at read time by normalized
 * title — no movie FK is stored, so a seeded title still renders (title
 * only, no poster/link) when MOPO's catalog does not have it yet.</p>
 */
@Entity
@Table(name = "ott_release")
public class OttRelease {

    /** Telugu original (made in Telugu) vs dubbed into Telugu. */
    public enum Origin {
        ORIGINAL, DUBBED
    }

    /** MANUAL = seeded/curated row; TMDB = live TMDB discover result (never persisted). */
    public enum Source {
        MANUAL, TMDB
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private String title;

    /** Canonical display name, e.g. "Netflix", "Prime Video", "ZEE5", "SonyLIV", "aha". */
    @Column(nullable = false)
    private String platform;

    /** The date the title started streaming on this platform. */
    @Column(nullable = false)
    private LocalDate ottReleaseDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Origin origin = Origin.ORIGINAL;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Source source = Source.MANUAL;

    /** TMDB id when known (used to match the movie catalog); null for manual-only rows. */
    private Integer tmdbId;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;

    public OttRelease() {
    }

    public OttRelease(String title, String platform, LocalDate ottReleaseDate, Origin origin, Source source) {
        this.title = title;
        this.platform = platform;
        this.ottReleaseDate = ottReleaseDate;
        this.origin = origin;
        this.source = source;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
        updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public LocalDate getOttReleaseDate() { return ottReleaseDate; }
    public void setOttReleaseDate(LocalDate ottReleaseDate) { this.ottReleaseDate = ottReleaseDate; }
    public Origin getOrigin() { return origin; }
    public void setOrigin(Origin origin) { this.origin = origin; }
    public Source getSource() { return source; }
    public void setSource(Source source) { this.source = source; }
    public Integer getTmdbId() { return tmdbId; }
    public void setTmdbId(Integer tmdbId) { this.tmdbId = tmdbId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
