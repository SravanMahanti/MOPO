package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/** V45 movie_external_id: stable identity across sources, UNIQUE(source, external_id).
 *  Identifiers only — no TMDB/IMDb metadata is stored here. */
@Entity
@Table(name = "movie_external_id",
        uniqueConstraints = @UniqueConstraint(name = "uk_movie_external_id",
                columnNames = {"source", "external_id"}))
public class MovieExternalId {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    @Column(name = "movie_id", nullable = false) private Long movieId;
    @Column(nullable = false, length = 50) private String source;
    @Column(name = "external_id", nullable = false, length = 255) private String externalId;
    @Column(name = "created_at") private LocalDateTime createdAt;
    @Column(name = "updated_at") private LocalDateTime updatedAt;
    public MovieExternalId() {}
    public MovieExternalId(Long movieId, String source, String externalId) {
        this.movieId = movieId; this.source = source; this.externalId = externalId;
        this.createdAt = LocalDateTime.now(); this.updatedAt = this.createdAt;
    }
    public Long getId() { return id; } public void setId(Long id) { this.id = id; }
    public Long getMovieId() { return movieId; } public void setMovieId(Long v) { movieId = v; }
    public String getSource() { return source; } public void setSource(String v) { source = v; }
    public String getExternalId() { return externalId; } public void setExternalId(String v) { externalId = v; }
    public LocalDateTime getCreatedAt() { return createdAt; } public void setCreatedAt(LocalDateTime v) { createdAt = v; }
    public LocalDateTime getUpdatedAt() { return updatedAt; } public void setUpdatedAt(LocalDateTime v) { updatedAt = v; }
}
