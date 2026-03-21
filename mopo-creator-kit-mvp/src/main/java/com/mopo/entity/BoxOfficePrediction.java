package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

@Entity
@Table(name = "box_office_prediction")
public class BoxOfficePrediction {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long movieId;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String predictionJson;

    @Column(nullable = false)
    private LocalDateTime predictedAt = LocalDateTime.now();

    @Column(nullable = false)
    private Long requestedBy;

    private Long marketingBudget;

    @Column(length = 500)
    private String targetMarkets;

    public BoxOfficePrediction() {
    }

    public BoxOfficePrediction(Long movieId, String predictionJson, Long requestedBy,
                               Long marketingBudget, String targetMarkets) {
        this.movieId = movieId;
        this.predictionJson = predictionJson;
        this.requestedBy = requestedBy;
        this.marketingBudget = marketingBudget;
        this.targetMarkets = targetMarkets;
        this.predictedAt = LocalDateTime.now();
    }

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

    public String getPredictionJson() {
        return predictionJson;
    }

    public void setPredictionJson(String predictionJson) {
        this.predictionJson = predictionJson;
    }

    public LocalDateTime getPredictedAt() {
        return predictedAt;
    }

    public void setPredictedAt(LocalDateTime predictedAt) {
        this.predictedAt = predictedAt;
    }

    public Long getRequestedBy() {
        return requestedBy;
    }

    public void setRequestedBy(Long requestedBy) {
        this.requestedBy = requestedBy;
    }

    public Long getMarketingBudget() {
        return marketingBudget;
    }

    public void setMarketingBudget(Long marketingBudget) {
        this.marketingBudget = marketingBudget;
    }

    public String getTargetMarkets() {
        return targetMarkets;
    }

    public void setTargetMarkets(String targetMarkets) {
        this.targetMarkets = targetMarkets;
    }
}
