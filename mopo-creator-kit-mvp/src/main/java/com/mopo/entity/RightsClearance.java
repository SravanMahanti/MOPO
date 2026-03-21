package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Entity representing a film rights clearance analysis.
 * Stores the results of AI-powered chain of title and rights verification.
 */
@Entity
@Table(name = "rights_clearance")
public class RightsClearance {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long movieId;

    @Column(nullable = false)
    private String movieTitle;

    @Column(nullable = false)
    private Long requestedBy;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Status status = Status.PENDING;

    @Column(name = "overall_score")
    private Integer overallScore; // 0-100

    @Enumerated(EnumType.STRING)
    @Column(name = "risk_level")
    private RiskLevel riskLevel;

    @Column(name = "analysis_result", columnDefinition = "TEXT")
    private String analysisResult; // JSON

    @Column(name = "territories_analyzed", columnDefinition = "TEXT")
    private String territoriesAnalyzed; // JSON array

    @Column(name = "rights_types_checked", columnDefinition = "TEXT")
    private String rightsTypesChecked; // JSON array

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now();

    @Column(name = "completed_at")
    private LocalDateTime completedAt;

    public enum Status {
        PENDING, ANALYZING, COMPLETED, FAILED
    }

    public enum RiskLevel {
        LOW, MEDIUM, HIGH, CRITICAL
    }

    public RightsClearance() {
    }

    public RightsClearance(Long movieId, String movieTitle, Long requestedBy) {
        this.movieId = movieId;
        this.movieTitle = movieTitle;
        this.requestedBy = requestedBy;
        this.status = Status.PENDING;
        this.createdAt = LocalDateTime.now();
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

    public String getMovieTitle() {
        return movieTitle;
    }

    public void setMovieTitle(String movieTitle) {
        this.movieTitle = movieTitle;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(Long requestedBy) {
        this.requestedBy = requestedBy;
    }

    public Status getStatus() {
        return status;
    }

    public void setStatus(Status status) {
        this.status = status;
    }

    public Integer getOverallScore() {
        return overallScore;
    }

    public void setOverallScore(Integer overallScore) {
        this.overallScore = overallScore;
    }

    public RiskLevel getRiskLevel() {
        return riskLevel;
    }

    public void setRiskLevel(RiskLevel riskLevel) {
        this.riskLevel = riskLevel;
    }

    public String getAnalysisResult() {
        return analysisResult;
    }

    public void setAnalysisResult(String analysisResult) {
        this.analysisResult = analysisResult;
    }

    public String getTerritoriesAnalyzed() {
        return territoriesAnalyzed;
    }

    public void setTerritoriesAnalyzed(String territoriesAnalyzed) {
        this.territoriesAnalyzed = territoriesAnalyzed;
    }

    public String getRightsTypesChecked() {
        return rightsTypesChecked;
    }

    public void setRightsTypesChecked(String rightsTypesChecked) {
        this.rightsTypesChecked = rightsTypesChecked;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public void setCreatedAt(LocalDateTime createdAt) {
        this.createdAt = createdAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }
}
