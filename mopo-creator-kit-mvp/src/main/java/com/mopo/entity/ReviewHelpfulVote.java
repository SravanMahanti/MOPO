package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One user's "helpful" vote on a movie review (IMDb item 5, small core).
 * One vote per user per review — enforced by the unique constraint and
 * by the service check.
 */
@Entity
@Table(name = "review_helpful_vote",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_review_helpful_vote",
                columnNames = {"review_id", "user_id"}))
public class ReviewHelpfulVote {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "review_id")
    private MovieReview review;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private LocalDateTime createdAt;

    public ReviewHelpfulVote() {
        this.createdAt = LocalDateTime.now();
    }

    public ReviewHelpfulVote(MovieReview review, User user) {
        this.review = review;
        this.user = user;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public MovieReview getReview() { return review; }
    public void setReview(MovieReview review) { this.review = review; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
