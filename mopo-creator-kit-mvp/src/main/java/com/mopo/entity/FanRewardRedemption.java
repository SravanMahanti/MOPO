package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class FanRewardRedemption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne(optional = false)
    @JoinColumn(name = "reward_id")
    private FanReward reward;

    @Column(nullable = false)
    private Integer pointsSpent;

    private LocalDateTime redeemedAt;

    public FanRewardRedemption() {
        this.redeemedAt = LocalDateTime.now();
    }

    public FanRewardRedemption(User user, FanReward reward, Integer pointsSpent) {
        this.user = user;
        this.reward = reward;
        this.pointsSpent = pointsSpent;
        this.redeemedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public FanReward getReward() { return reward; }
    public void setReward(FanReward reward) { this.reward = reward; }

    public Integer getPointsSpent() { return pointsSpent; }
    public void setPointsSpent(Integer pointsSpent) { this.pointsSpent = pointsSpent; }

    public LocalDateTime getRedeemedAt() { return redeemedAt; }
    public void setRedeemedAt(LocalDateTime redeemedAt) { this.redeemedAt = redeemedAt; }
}
