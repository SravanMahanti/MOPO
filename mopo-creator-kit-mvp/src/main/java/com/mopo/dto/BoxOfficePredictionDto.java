package com.mopo.dto;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;
import java.util.Map;

public class BoxOfficePredictionDto {
    @JsonProperty("predicted_opening_weekend")
    private Long predictedOpeningWeekend;

    @JsonProperty("predicted_domestic_total")
    private Long predictedDomesticTotal;

    @JsonProperty("predicted_worldwide_total")
    private Long predictedWorldwideTotal;

    @JsonProperty("confidence_score")
    private Integer confidenceScore;

    @JsonProperty("comparable_films")
    private List<String> comparableFilms;

    @JsonProperty("key_risk_factors")
    private List<String> keyRiskFactors;

    @JsonProperty("key_strengths")
    private List<String> keyStrengths;

    @JsonProperty("market_breakdown")
    private Map<String, Long> marketBreakdown;

    public BoxOfficePredictionDto() {
    }

    public Long getPredictedOpeningWeekend() {
        return predictedOpeningWeekend;
    }

    public void setPredictedOpeningWeekend(Long predictedOpeningWeekend) {
        this.predictedOpeningWeekend = predictedOpeningWeekend;
    }

    public Long getPredictedDomesticTotal() {
        return predictedDomesticTotal;
    }

    public void setPredictedDomesticTotal(Long predictedDomesticTotal) {
        this.predictedDomesticTotal = predictedDomesticTotal;
    }

    public Long getPredictedWorldwideTotal() {
        return predictedWorldwideTotal;
    }

    public void setPredictedWorldwideTotal(Long predictedWorldwideTotal) {
        this.predictedWorldwideTotal = predictedWorldwideTotal;
    }

    public Integer getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(Integer confidenceScore) {
        this.confidenceScore = confidenceScore;
    }

    public List<String> getComparableFilms() {
        return comparableFilms;
    }

    public void setComparableFilms(List<String> comparableFilms) {
        this.comparableFilms = comparableFilms;
    }

    public List<String> getKeyRiskFactors() {
        return keyRiskFactors;
    }

    public void setKeyRiskFactors(List<String> keyRiskFactors) {
        this.keyRiskFactors = keyRiskFactors;
    }

    public List<String> getKeyStrengths() {
        return keyStrengths;
    }

    public void setKeyStrengths(List<String> keyStrengths) {
        this.keyStrengths = keyStrengths;
    }

    public Map<String, Long> getMarketBreakdown() {
        return marketBreakdown;
    }

    public void setMarketBreakdown(Map<String, Long> marketBreakdown) {
        this.marketBreakdown = marketBreakdown;
    }
}
