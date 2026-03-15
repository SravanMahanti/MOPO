package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
public class FanBadge {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false, length = 50)
    private String badgeType;

    @Column(nullable = false, length = 100)
    private String badgeName;

    @Column(length = 500)
    private String badgeDescription;

    @Column(length = 50)
    private String badgeIcon;

    private LocalDateTime earnedAt;

    public FanBadge() {
        this.earnedAt = LocalDateTime.now();
    }

    public FanBadge(User user, String badgeType, String badgeName, String badgeDescription, String badgeIcon) {
        this.user = user;
        this.badgeType = badgeType;
        this.badgeName = badgeName;
        this.badgeDescription = badgeDescription;
        this.badgeIcon = badgeIcon;
        this.earnedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public String getBadgeType() { return badgeType; }
    public void setBadgeType(String badgeType) { this.badgeType = badgeType; }

    public String getBadgeName() { return badgeName; }
    public void setBadgeName(String badgeName) { this.badgeName = badgeName; }

    public String getBadgeDescription() { return badgeDescription; }
    public void setBadgeDescription(String badgeDescription) { this.badgeDescription = badgeDescription; }

    public String getBadgeIcon() { return badgeIcon; }
    public void setBadgeIcon(String badgeIcon) { this.badgeIcon = badgeIcon; }

    public LocalDateTime getEarnedAt() { return earnedAt; }
    public void setEarnedAt(LocalDateTime earnedAt) { this.earnedAt = earnedAt; }
}
