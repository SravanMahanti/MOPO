package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "deal_offer")
public class DealOffer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private User user;

    @ManyToOne
    @JoinColumn(name = "film_metadata_id")
    private FilmMetadata filmMetadata;

    @Column(name = "platform")
    private String platform;

    @Column(name = "offer_amount", precision = 10, scale = 2)
    private BigDecimal offerAmount;

    @Column(name = "term_years")
    private Integer termYears;

    @Column(name = "territory")
    private String territory;

    @Column(name = "deal_grade")
    private String dealGrade; // "EXCELLENT", "GOOD", "FAIR", "BAD"

    @Column(name = "market_variance_percent", precision = 5, scale = 2)
    private BigDecimal marketVariancePercent; // Positive = above market, Negative = below market

    @Column(name = "market_value_min", precision = 10, scale = 2)
    private BigDecimal marketValueMin;

    @Column(name = "market_value_max", precision = 10, scale = 2)
    private BigDecimal marketValueMax;

    @Column(name = "ai_insights", columnDefinition = "TEXT")
    private String aiInsights;

    @Column(name = "created_at")
    private LocalDateTime createdAt;

    public DealOffer() {
        this.createdAt = LocalDateTime.now();
    }

    // Getters and Setters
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

    public FilmMetadata getFilmMetadata() {
        return filmMetadata;
    }

    public void setFilmMetadata(FilmMetadata filmMetadata) {
        this.filmMetadata = filmMetadata;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public BigDecimal getOfferAmount() {
        return offerAmount;
    }

    public void setOfferAmount(BigDecimal offerAmount) {
        this.offerAmount = offerAmount;
    }

    public Integer getTermYears() {
        return termYears;
    }

    public void setTermYears(Integer termYears) {
        this.termYears = termYears;
    }

    public String getTerritory() {
        return territory;
    }

    public void setTerritory(String territory) {
        this.territory = territory;
    }

    public String getDealGrade() {
        return dealGrade;
    }

    public void setDealGrade(String dealGrade) {
        this.dealGrade = dealGrade;
    }

    public BigDecimal getMarketVariancePercent() {
        return marketVariancePercent;
    }

    public void setMarketVariancePercent(BigDecimal marketVariancePercent) {
        this.marketVariancePercent = marketVariancePercent;
    }

    public BigDecimal getMarketValueMin() {
        return marketValueMin;
    }

    public void setMarketValueMin(BigDecimal marketValueMin) {
        this.marketValueMin = marketValueMin;
    }

    public BigDecimal getMarketValueMax() {
        return marketValueMax;
    }

    public void setMarketValueMax(BigDecimal marketValueMax) {
        this.marketValueMax = marketValueMax;
    }

    public String getAiInsights() {
        return aiInsights;
    }

    public void setAiInsights(String aiInsights) {
        this.aiInsights = aiInsights;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}

