package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One trivia fact on a movie page (IMDb item 1, "Did you know").
 * Producer/fan-submitted; only admin-approved facts are shown publicly.
 * Trivia doubles as the question bank for P2b quiz contests.
 */
@Entity
@Table(name = "movie_trivia")
public class MovieTrivia {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @Column(length = 1000, nullable = false)
    private String fact;

    @ManyToOne
    @JoinColumn(name = "submitted_by_id")
    private User submittedBy;

    @Column(nullable = false)
    private boolean approved = false;

    private LocalDateTime createdAt;

    public MovieTrivia() {
        this.createdAt = LocalDateTime.now();
    }

    public MovieTrivia(Movie movie, String fact, User submittedBy) {
        this.movie = movie;
        this.fact = fact;
        this.submittedBy = submittedBy;
        this.approved = false;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public String getFact() { return fact; }
    public void setFact(String fact) { this.fact = fact; }

    public User getSubmittedBy() { return submittedBy; }
    public void setSubmittedBy(User submittedBy) { this.submittedBy = submittedBy; }

    public boolean isApproved() { return approved; }
    public void setApproved(boolean approved) { this.approved = approved; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
