package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "subscription_plan")
public class SubscriptionPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, unique = true, length = 50)
    private SubscriptionTier tier;

    @Column(nullable = false)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(nullable = false, precision = 10, scale = 2)
    private BigDecimal monthlyPriceUsd;

    @Column(length = 255)
    private String stripePriceId;

    private Integer maxCampaigns;

    private Integer maxMovies;

    private Boolean piracyDetection;

    private Boolean aiValuation;

    private Boolean advancedAnalytics;

    private Boolean active;

    private LocalDateTime createdAt;

    public SubscriptionPlan() {
        this.active = true;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public SubscriptionTier getTier() { return tier; }
    public void setTier(SubscriptionTier tier) { this.tier = tier; }

    public String getName() { return name; }
    public void setName(String name) { this.name = name; }

    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }

    public BigDecimal getMonthlyPriceUsd() { return monthlyPriceUsd; }
    public void setMonthlyPriceUsd(BigDecimal monthlyPriceUsd) { this.monthlyPriceUsd = monthlyPriceUsd; }

    public String getStripePriceId() { return stripePriceId; }
    public void setStripePriceId(String stripePriceId) { this.stripePriceId = stripePriceId; }

    public Integer getMaxCampaigns() { return maxCampaigns; }
    public void setMaxCampaigns(Integer maxCampaigns) { this.maxCampaigns = maxCampaigns; }

    public Integer getMaxMovies() { return maxMovies; }
    public void setMaxMovies(Integer maxMovies) { this.maxMovies = maxMovies; }

    public Boolean getPiracyDetection() { return piracyDetection; }
    public void setPiracyDetection(Boolean piracyDetection) { this.piracyDetection = piracyDetection; }

    public Boolean getAiValuation() { return aiValuation; }
    public void setAiValuation(Boolean aiValuation) { this.aiValuation = aiValuation; }

    public Boolean getAdvancedAnalytics() { return advancedAnalytics; }
    public void setAdvancedAnalytics(Boolean advancedAnalytics) { this.advancedAnalytics = advancedAnalytics; }

    public Boolean getActive() { return active; }
    public void setActive(Boolean active) { this.active = active; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
