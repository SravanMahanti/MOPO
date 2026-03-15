package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class FanPointsLedger {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private Integer points;

    @Column(nullable = false, length = 100)
    private String reason;

    @Column(nullable = false, length = 50)
    private String activityType;

    private Long referenceId;

    private LocalDateTime createdAt;

    public FanPointsLedger() {
        this.createdAt = LocalDateTime.now();
    }

    public FanPointsLedger(User user, Integer points, String reason, String activityType, Long referenceId) {
        this.user = user;
        this.points = points;
        this.reason = reason;
        this.activityType = activityType;
        this.referenceId = referenceId;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public Integer getPoints() { return points; }
    public void setPoints(Integer points) { this.points = points; }

    public String getReason() { return reason; }
    public void setReason(String reason) { this.reason = reason; }

    public String getActivityType() { return activityType; }
    public void setActivityType(String activityType) { this.activityType = activityType; }

    public Long getReferenceId() { return referenceId; }
    public void setReferenceId(Long referenceId) { this.referenceId = referenceId; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
