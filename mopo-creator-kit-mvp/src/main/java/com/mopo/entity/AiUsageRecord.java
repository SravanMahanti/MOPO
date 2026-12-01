package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One row per metered AI call, per user.
 *
 * <p>Metering is call-count based, not token based: one unit is one AI
 * supercut analysis (scene + transcript + clip ranking) or one AI
 * valuation / deal-grade call. The provider abstraction
 * ({@link com.mopo.service.AiProviderService}) does not expose token
 * counts, so token-level metering is a follow-up, not something invented
 * here. The {@code aiTier} column records which provider tier served the
 * call (CHEAP / MEDIUM / EXPENSIVE) so a future cost model can weight
 * units by tier. The monthly window is the calendar month (UTC); see
 * {@link com.mopo.service.AiUsageMeteringService} for the caps.</p>
 *
 * <p>Only calls where a real AI provider actually responded are recorded:
 * heuristic fallbacks (no provider configured, or the provider call
 * failed) cost nothing and record nothing.</p>
 */
@Entity
@Table(name = "ai_usage_record")
public class AiUsageRecord {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private AiFeature feature;

    @Column(name = "ai_tier", nullable = false, length = 20)
    private String aiTier;

    @Column(nullable = false)
    private int units = 1;

    @Column(name = "created_at", nullable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    public AiUsageRecord() {
    }

    public AiUsageRecord(User user, AiFeature feature, String aiTier, int units) {
        this.user = user;
        this.feature = feature;
        this.aiTier = aiTier;
        this.units = units;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public AiFeature getFeature() {
        return feature;
    }

    public void setFeature(AiFeature feature) {
        this.feature = feature;
    }

    public String getAiTier() {
        return aiTier;
    }

    public void setAiTier(String aiTier) {
        this.aiTier = aiTier;
    }

    public int getUnits() {
        return units;
    }

    public void setUnits(int units) {
        this.units = units;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
