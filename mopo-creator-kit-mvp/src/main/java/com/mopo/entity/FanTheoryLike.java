package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "fan_theory_like", uniqueConstraints = @UniqueConstraint(columnNames = {"theory_id", "user_id"}))
public class FanTheoryLike {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "theory_id")
    private FanTheory theory;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    private LocalDateTime likedAt;

    public FanTheoryLike() {
        this.likedAt = LocalDateTime.now();
    }

    public FanTheoryLike(FanTheory theory, User user) {
        this();
        this.theory = theory;
        this.user = user;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public FanTheory getTheory() { return theory; }
    public void setTheory(FanTheory theory) { this.theory = theory; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public LocalDateTime getLikedAt() { return likedAt; }
    public void setLikedAt(LocalDateTime likedAt) { this.likedAt = likedAt; }
}
