package com.mopo.buzz;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import java.time.LocalDate;

/**
 * A movie a studio/admin has opted into buzz tracking. movieId optionally links the MOPO catalog row; titles are denormalized so tracking works before catalog import.
 *
 * <p>Studio buzz MVP (Dec 2026). Foreign keys are plain id columns
 * (DB-level FKs in V48) to keep this package decoupled from the
 * catalog entities being edited by the parallel catalog build.</p>
 */
@Entity
@Table(name = "buzz_tracked_movie")
public class BuzzTrackedMovie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "movie_id")
    private Long movieId;
    @Column(name = "title_en", length = 255, nullable = false)
    private String titleEn;
    @Column(name = "title_te", length = 255)
    private String titleTe;
    @Column(name = "hero_name", length = 255)
    private String heroName;
    @Column(name = "heroine_name", length = 255)
    private String heroineName;
    @Column(name = "director_name", length = 255)
    private String directorName;
    @Column(name = "hashtags_csv", length = 1000)
    private String hashtagsCsv;
    @Column(name = "misspellings_csv", length = 1000)
    private String misspellingsCsv;
    @Column(name = "release_date")
    private LocalDate releaseDate;
    @Column(name = "owner_user_id")
    private Long ownerUserId;
    @Column(name = "active", nullable = false)
    private Boolean active;
    @Column(name = "tracking_phase", length = 32, nullable = false)
    private String trackingPhase;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public BuzzTrackedMovie() {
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
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getTitleEn() { return titleEn; }
    public void setTitleEn(String titleEn) { this.titleEn = titleEn; }
    public String getTitleTe() { return titleTe; }
    public void setTitleTe(String titleTe) { this.titleTe = titleTe; }
    public String getHeroName() { return heroName; }
    public void setHeroName(String heroName) { this.heroName = heroName; }
    public String getHeroineName() { return heroineName; }
    public void setHeroineName(String heroineName) { this.heroineName = heroineName; }
    public String getDirectorName() { return directorName; }
    public void setDirectorName(String directorName) { this.directorName = directorName; }
    public String getHashtagsCsv() { return hashtagsCsv; }
    public void setHashtagsCsv(String hashtagsCsv) { this.hashtagsCsv = hashtagsCsv; }
    public String getMisspellingsCsv() { return misspellingsCsv; }
    public void setMisspellingsCsv(String misspellingsCsv) { this.misspellingsCsv = misspellingsCsv; }
    public LocalDate getReleaseDate() { return releaseDate; }
    public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }
    public Long getOwnerUserId() { return ownerUserId; }
    public void setOwnerUserId(Long ownerUserId) { this.ownerUserId = ownerUserId; }
    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
    public String getTrackingPhase() { return trackingPhase; }
    public void setTrackingPhase(String trackingPhase) { this.trackingPhase = trackingPhase; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
