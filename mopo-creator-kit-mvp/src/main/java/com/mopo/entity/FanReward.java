package com.mopo.entity;

import jakarta.persistence.*;

@Entity
public class FanReward {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(length = 50)
    private String icon;

    @Column(nullable = false)
    private Integer pointsCost;

    @Column(nullable = false, length = 50)
    private String rewardType;

    private Boolean active;

    public FanReward() {
        this.active = true;
    }

    public FanReward(String name, String description, String icon, Integer pointsCost, String rewardType) {
        this.name = name;
        this.description = description;
        this.icon = icon;
        this.pointsCost = pointsCost;
        this.rewardType = rewardType;
        this.active = true;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public String getIcon() { return icon; }
    public void setIcon(String icon) { this.icon = icon; }

    public Integer getPointsCost() { return pointsCost; }
    public void setPointsCost(Integer pointsCost) { this.pointsCost = pointsCost; }

    public String getRewardType() { return rewardType; }
    public void setRewardType(String rewardType) { this.rewardType = rewardType; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }
}
