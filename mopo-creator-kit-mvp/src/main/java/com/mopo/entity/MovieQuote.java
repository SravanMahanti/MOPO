package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One memorable dialogue on a movie page (IMDb item 2, quotes).
 * Producer/fan-submitted; only admin-approved quotes are shown publicly.
 * Telugu punch dialogues are the most-shared film content there is.
 */
@Entity
@Table(name = "movie_quote")
public class MovieQuote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Column(length = 1000, nullable = false)
    private String quote;

    /** Character who says the line, when known. */
    @Column(length = 255)
    private String character;

    @ManyToOne
    @JoinColumn(name = "submitted_by_id")
    private User submittedBy;

    @Column(nullable = false)
    private boolean approved = false;

    private LocalDateTime createdAt;

    public MovieQuote() {
        this.createdAt = LocalDateTime.now();
    }

    public MovieQuote(Movie movie, String quote, String character, User submittedBy) {
        this.movie = movie;
        this.quote = quote;
        this.character = character;
        this.submittedBy = submittedBy;
        this.approved = false;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public String getQuote() { return quote; }
    public void setQuote(String quote) { this.quote = quote; }

    public String getCharacter() { return character; }
    public void setCharacter(String character) { this.character = character; }

    public User getSubmittedBy() { return submittedBy; }
    public void setSubmittedBy(User submittedBy) { this.submittedBy = submittedBy; }

    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
