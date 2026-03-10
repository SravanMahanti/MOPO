package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "film_metadata")
public class FilmMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Column(name = "imdb_id")
    private String imdbId;

    @Column(name = "cast_social_reach")
    private Integer castSocialReach; // Total followers across all cast

    @Column(name = "visual_tone_score", precision = 5, scale = 2)
    private BigDecimal visualToneScore; // 0-100 score for visual appeal

    @Column(name = "letterboxd_activity_score", precision = 5, scale = 2)
    private BigDecimal letterboxdActivityScore; // Activity on Letterboxd

    @Column(name = "genre_heat_score", precision = 5, scale = 2)
    private BigDecimal genreHeatScore; // Current genre popularity

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    public FilmMetadata() {
        this.createdAt = LocalDateTime.now();
        this.updatedAt = LocalDateTime.now();
    }

    @PreUpdate
    protected void onUpdate() {
        this.updatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Movie getMovie() {
        return movie;
    }

    public void setMovie(Movie movie) {
        this.movie = movie;
    }

    public String getImdbId() {
        return imdbId;
    }

    public void setImdbId(String imdbId) {
        this.imdbId = imdbId;
    }

    public Integer getCastSocialReach() {
        return castSocialReach;
    }

    public void setCastSocialReach(Integer castSocialReach) {
        this.castSocialReach = castSocialReach;
    }

    public BigDecimal getVisualToneScore() {
        return visualToneScore;
    }

    public void setVisualToneScore(BigDecimal visualToneScore) {
        this.visualToneScore = visualToneScore;
    }

    public BigDecimal getLetterboxdActivityScore() {
        return letterboxdActivityScore;
    }

    public void setLetterboxdActivityScore(BigDecimal letterboxdActivityScore) {
        this.letterboxdActivityScore = letterboxdActivityScore;
    }

    public BigDecimal getGenreHeatScore() {
        return genreHeatScore;
    }

    public void setGenreHeatScore(BigDecimal genreHeatScore) {
        this.genreHeatScore = genreHeatScore;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public void setUpdatedAt(LocalDateTime updatedAt) {
        this.updatedAt = updatedAt;
    }
}

