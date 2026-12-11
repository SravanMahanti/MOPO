package com.mopo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

/**
 * Per-field provenance for (possibly merged) catalog records — maps the
 * movie_field_source table from V45. One row per (movie, field, source),
 * e.g. (42, 'director', 'wikidata', 'CC0', 'Q12345'), so mixed-source
 * records stay auditable field by field (important because TMDB metadata
 * must never enter AI context, while Wikidata CC0 fields may).
 */
@Entity
@Table(name = "movie_field_source",
        uniqueConstraints = @UniqueConstraint(name = "uk_movie_field_source",
                columnNames = {"movie_id", "field_name", "source"}))
public class MovieFieldSource {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "movie_id", nullable = false)
    private Long movieId;

    @Column(name = "field_name", nullable = false, length = 100)
    private String fieldName;

    @Column(nullable = false, length = 50)
    private String source;

    @Column(length = 100)
    private String license;

    @Column(name = "source_id", length = 255)
    private String sourceId;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    public MovieFieldSource() {
    }

    public MovieFieldSource(Long movieId, String fieldName, String source,
                            String license, String sourceId) {
        this.movieId = movieId;
        this.fieldName = fieldName;
        this.source = source;
        this.license = license;
        this.sourceId = sourceId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getFieldName() { return fieldName; }
    public void setFieldName(String fieldName) { this.fieldName = fieldName; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public String getLicense() { return license; }
    public void setLicense(String license) { this.license = license; }
    public String getSourceId() { return sourceId; }
    public void setSourceId(String sourceId) { this.sourceId = sourceId; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
