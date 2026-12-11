package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;

/** V45 movie_version, UNIQUE(movie_id, version_type, language_code);
 *  version_type original/dubbed/bilingual. */
@Entity
@Table(name = "movie_version",
        uniqueConstraints = @UniqueConstraint(name = "uk_movie_version",
                columnNames = {"movie_id", "version_type", "language_code"}))
public class MovieVersion {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "movie_id", nullable = false) private Long movieId;
    @Column(name = "version_type", nullable = false, length = 30) private String versionType;
    @Column(name = "language_code", length = 10) private String languageCode;
    @Column(name = "release_status", length = 30) private String releaseStatus;
    @Column(name = "release_date") private LocalDate releaseDate;
    @Column(length = 500) private String title;
    @Column(length = 50) private String source;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;
    public MovieVersion() {}
    public MovieVersion(Long movieId, String versionType, String languageCode,
                        String releaseStatus, LocalDate releaseDate, String title, String source) {
        this.movieId = movieId; this.versionType = versionType; this.languageCode = languageCode;
        this.releaseStatus = releaseStatus; this.releaseDate = releaseDate;
        this.title = title; this.source = source;
        this.createdAt = LocalDateTime.now(); this.updatedAt = this.createdAt;
    }
    public Long getId() { return id; } public void setId(Long id) { this.id = id; }
    public Long getMovieId() { return movieId; } public void setMovieId(Long v) { movieId = v; }
    public String getVersionType() { return versionType; } public void setVersionType(String v) { versionType = v; }
    public String getLanguageCode() { return languageCode; } public void setLanguageCode(String v) { languageCode = v; }
    public String getReleaseStatus() { return releaseStatus; } public void setReleaseStatus(String v) { releaseStatus = v; }
    public LocalDate getReleaseDate() { return releaseDate; } public void setReleaseDate(LocalDate v) { releaseDate = v; }
    public String getTitle() { return title; } public void setTitle(String v) { title = v; }
    public String getSource() { return source; } public void setSource(String v) { source = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
