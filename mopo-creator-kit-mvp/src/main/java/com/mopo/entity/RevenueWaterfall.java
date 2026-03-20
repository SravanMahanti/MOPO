package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;

@Entity
@Table(name = "revenue_waterfall")
public class RevenueWaterfall {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long movieId;

    @Column(nullable = false)
    private Long userId;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal totalRevenue;

    @Column(precision = 19, scale = 2)
    private BigDecimal producerNet;

    @Column(precision = 10, scale = 2)
    private BigDecimal roi;

    @Column(columnDefinition = "TEXT")
    private String waterfallJson;

    @Column(columnDefinition = "TEXT")
    private String aiInsight;

    @Column(nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    public RevenueWaterfall() {
    }

    public RevenueWaterfall(Long movieId, Long userId, BigDecimal totalRevenue) {
        this.movieId = movieId;
        this.userId = userId;
        this.totalRevenue = totalRevenue;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Long getMovieId() {
        return movieId;
    }

    public void setMovieId(Long movieId) {
        this.movieId = movieId;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public BigDecimal getTotalRevenue() {
        return totalRevenue;
    }

    public void setTotalRevenue(BigDecimal totalRevenue) {
        this.totalRevenue = totalRevenue;
    }

    public BigDecimal getProducerNet() {
        return producerNet;
    }

    public void setProducerNet(BigDecimal producerNet) {
        this.producerNet = producerNet;
    }

    public BigDecimal getRoi() {
        return roi;
    }

    public void setRoi(BigDecimal roi) {
        this.roi = roi;
    }

    public String getWaterfallJson() {
        return waterfallJson;
    }

    public void setWaterfallJson(String waterfallJson) {
        this.waterfallJson = waterfallJson;
    }

    public String getAiInsight() {
        return aiInsight;
    }

    public void setAiInsight(String aiInsight) {
        this.aiInsight = aiInsight;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }
}
