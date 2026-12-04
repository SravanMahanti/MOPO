package com.mopo.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.time.LocalDateTime;

@Entity
public class FanComment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;

    @ManyToOne
    @JoinColumn(name = "promotion_id")
    private Promotion promotion;

    @NotBlank
    @Size(max = 1000)
    @Column(nullable = false, length = 1000)
    private String commentText;

    /** IMDb item 5: marks the comment as containing spoilers. */
    @Column(nullable = false)
    private boolean spoiler = false;

    private LocalDateTime createdAt;

    public FanComment() {
        this.createdAt = LocalDateTime.now();
    }

    public FanComment(User user, Movie movie, String commentText) {
        this.user = user;
        this.movie = movie;
        this.commentText = commentText;
        this.createdAt = LocalDateTime.now();
    }

    public FanComment(User user, Promotion promotion, String commentText) {
        this.user = user;
        this.promotion = promotion;
        this.commentText = commentText;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Movie getMovie() { return movie; }
    public void setMovie(Movie movie) { this.movie = movie; }

    public Promotion getPromotion() { return promotion; }
    public void setPromotion(Promotion promotion) { this.promotion = promotion; }

    public String getCommentText() { return commentText; }
    public void setCommentText(String commentText) { this.commentText = commentText; }

    public boolean isSpoiler() { return spoiler; }
    public void setSpoiler(boolean spoiler) { this.spoiler = spoiler; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
