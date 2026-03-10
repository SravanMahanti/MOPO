package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "valuation_result")
public class ValuationResult {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "film_metadata_id")
    private FilmMetadata filmMetadata;

    @Column(name = "platform")
    private String platform; // "Tubi", "Pluto TV", "Amazon Prime", etc.

    @Column(name = "valuation_type")
    private String valuationType; // "AVOD", "SVOD", "FAST"

    @Column(name = "min_value", precision = 10, scale = 2)
    private BigDecimal minValue;

    @Column(name = "max_value", precision = 10, scale = 2)
    private BigDecimal maxValue;

    @Column(name = "currency", length = 3)
    private String currency = "USD";

    @Column(name = "territory")
    private String territory; // "US", "UK", "DE", etc.

    @Column(name = "confidence_score", precision = 3, scale = 2)
    private BigDecimal confidenceScore; // 0.00 to 1.00

    @Column(name = "period")
    private String period; // "per_year", "per_month", "flat_fee"

    @Column(name = "calculated_at")
    private LocalDateTime calculatedAt;

    @Column(name = "estimated_views")
    private Long estimatedViews; // For AVOD calculations

    @Column(name = "fast_channel_suitability")
    private String fastChannelSuitability; // "High", "Medium", "Low"

    public ValuationResult() {
        this.calculatedAt = LocalDateTime.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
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

    public String getValuationType() {
        return valuationType;
    }

    public void setValuationType(String valuationType) {
        this.valuationType = valuationType;
    }

    public BigDecimal getMinValue() {
        return minValue;
    }

    public void setMinValue(BigDecimal minValue) {
        this.minValue = minValue;
    }

    public BigDecimal getMaxValue() {
        return maxValue;
    }

    public void setMaxValue(BigDecimal maxValue) {
        this.maxValue = maxValue;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public String getTerritory() {
        return territory;
    }

    public void setTerritory(String territory) {
        this.territory = territory;
    }

    public BigDecimal getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(BigDecimal confidenceScore) {
        this.confidenceScore = confidenceScore;
    }

    public String getPeriod() {
        return period;
    }

    public void setPeriod(String period) {
        this.period = period;
    }

    public LocalDateTime getCalculatedAt() {
        return calculatedAt;
    }

    public void setCalculatedAt(LocalDateTime calculatedAt) {
        this.calculatedAt = calculatedAt;
    }

    public Long getEstimatedViews() {
        return estimatedViews;
    }

    public void setEstimatedViews(Long estimatedViews) {
        this.estimatedViews = estimatedViews;
    }

    public String getFastChannelSuitability() {
        return fastChannelSuitability;
    }

    public void setFastChannelSuitability(String fastChannelSuitability) {
        this.fastChannelSuitability = fastChannelSuitability;
    }
}

