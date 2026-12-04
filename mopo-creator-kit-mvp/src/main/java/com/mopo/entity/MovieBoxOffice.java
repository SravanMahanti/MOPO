package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * Box office & awards strip for one movie (IMDb item 3). Kept in a
 * separate entity on purpose: the core {@link Movie} entity is owned by
 * the TMDB sync, which could overwrite producer-entered figures.
 * One row per movie; figures are producer-entered (source PRODUCER)
 * unless the row was never set, in which case the public endpoint falls
 * back to the movie's TMDB budget/revenue (source TMDB).
 */
@Entity
@Table(name = "movie_box_office")
public class MovieBoxOffice {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne(optional = false)
    @JoinColumn(name = "movie_id", unique = true)
    private Movie movie;

    /** Production budget, in the movie's local currency as reported. */
    private BigDecimal budget;

    /** Opening-weekend gross, when known. */
    private BigDecimal openingGross;

    /** Worldwide gross, when known. */
    private BigDecimal worldwideGross;

    /** Short awards line, e.g. "12 wins & 3 nominations". */
    @Column(length = 500)
    private String awardsLine;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private BoxOfficeSource source = BoxOfficeSource.PRODUCER;

    private LocalDateTime updatedAt;

    public MovieBoxOffice() {
        this.updatedAt = LocalDateTime.now();
    }

    public MovieBoxOffice(Movie movie) {
        this.movie = movie;
        this.source = BoxOfficeSource.PRODUCER;
        this.updatedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public BigDecimal getBudget() { return budget; }
    public void setBudget(BigDecimal budget) { this.budget = budget; }

    public BigDecimal getOpeningGross() { return openingGross; }
    public void setOpeningGross(BigDecimal openingGross) { this.openingGross = openingGross; }

    public BigDecimal getWorldwideGross() { return worldwideGross; }
    public void setWorldwideGross(BigDecimal worldwideGross) { this.worldwideGross = worldwideGross; }

    public String getAwardsLine() { return awardsLine; }
    public void setAwardsLine(String awardsLine) { this.awardsLine = awardsLine; }

    public BoxOfficeSource getSource() { return source; }
    public void setSource(BoxOfficeSource source) { this.source = source; }

    public LocalDateTime getUpdatedAt() { return updatedAt; }
    public void setUpdatedAt(LocalDateTime updatedAt) { this.updatedAt = updatedAt; }
}
