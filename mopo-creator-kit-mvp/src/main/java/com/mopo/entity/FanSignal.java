package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Fan Signal — aggregate fan enthusiasm signals visible to studios.
 * Fans can signal: SEQUEL_REQUEST, HYPE, RECOMMEND, MERCHANDISE_INTEREST
 */
@Entity
@Table(name = "fan_signals", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"user_id", "movie_id", "signal_type"})
})
public class FanSignal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(name = "movie_id", nullable = false)
    private Long movieId;

    @Column(name = "signal_type", nullable = false, length = 50)
    private String signalType; // SEQUEL_REQUEST, HYPE, RECOMMEND, MERCHANDISE_INTEREST

    @Column(length = 500)
    private String message; // Optional fan message

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Long getUserId() { return userId; }
    public void setUserId(Long userId) { this.userId = userId; }

    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }

    public String getSignalType() { return signalType; }
    public void setSignalType(String signalType) { this.signalType = signalType; }

    public String getMessage() { return message; }
    public void setMessage(String message) { this.message = message; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
