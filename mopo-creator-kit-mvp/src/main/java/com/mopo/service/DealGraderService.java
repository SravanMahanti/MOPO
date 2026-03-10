package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;

@Service
public class DealGraderService {

    @Autowired
    private ValuationResultRepository valuationResultRepository;

    @Autowired
    private DealOfferRepository dealOfferRepository;


    /**
     * Grade a deal offer against market rates
     */
    @Transactional
    public DealOffer gradeDeal(User user, FilmMetadata filmMetadata, String platform, 
                               BigDecimal offerAmount, Integer termYears, String territory) {
        
        // Find matching valuation
        List<ValuationResult> valuations = valuationResultRepository
                .findByFilmMetadataAndPlatform(filmMetadata, platform);
        
        ValuationResult valuation = valuations.stream()
                .filter(v -> territory.equals(v.getTerritory()))
                .findFirst()
                .orElse(valuations.isEmpty() ? null : valuations.get(0));

        DealOffer deal = new DealOffer();
        deal.setUser(user);
        deal.setFilmMetadata(filmMetadata);
        deal.setPlatform(platform);
        deal.setOfferAmount(offerAmount);
        deal.setTermYears(termYears);
        deal.setTerritory(territory);

        if (valuation == null) {
            // No valuation available
            deal.setDealGrade("UNKNOWN");
            deal.setMarketVariancePercent(BigDecimal.ZERO);
            return dealOfferRepository.save(deal);
        }

        // Calculate annual market value
        BigDecimal annualMarketValue;
        if ("flat_fee".equals(valuation.getPeriod())) {
            // For flat fees, divide by term years
            annualMarketValue = valuation.getMinValue()
                    .add(valuation.getMaxValue())
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP)
                    .divide(BigDecimal.valueOf(termYears), 2, RoundingMode.HALF_UP);
        } else {
            // For per_year valuations, use average
            annualMarketValue = valuation.getMinValue()
                    .add(valuation.getMaxValue())
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
        }

        // Calculate total market value for the term
        BigDecimal totalMarketValue = annualMarketValue.multiply(BigDecimal.valueOf(termYears));
        deal.setMarketValueMin(valuation.getMinValue().multiply(BigDecimal.valueOf(termYears)));
        deal.setMarketValueMax(valuation.getMaxValue().multiply(BigDecimal.valueOf(termYears)));

        // Calculate variance percentage
        BigDecimal variance = offerAmount.subtract(totalMarketValue)
                .divide(totalMarketValue, 4, RoundingMode.HALF_UP)
                .multiply(BigDecimal.valueOf(100));
        deal.setMarketVariancePercent(variance);

        // Determine grade
        String grade = determineGrade(variance);
        deal.setDealGrade(grade);

        return dealOfferRepository.save(deal);
    }

    /**
     * Determine deal grade based on variance
     */
    private String determineGrade(BigDecimal variancePercent) {
        double variance = variancePercent.doubleValue();
        
        if (variance >= 20) {
            return "EXCELLENT"; // 20%+ above market
        } else if (variance >= 5) {
            return "GOOD"; // 5-20% above market
        } else if (variance >= -5) {
            return "FAIR"; // Within 5% of market
        } else if (variance >= -30) {
            return "BAD"; // 5-30% below market
        } else {
            return "VERY_BAD"; // More than 30% below market
        }
    }

    /**
     * Get deal grade description
     */
    public String getGradeDescription(String grade) {
        switch (grade) {
            case "EXCELLENT":
                return "Excellent Deal - Sign immediately!";
            case "GOOD":
                return "Good Deal - Above market rate";
            case "FAIR":
                return "Fair Deal - Close to market rate";
            case "BAD":
                return "Bad Deal - Below market rate, negotiate";
            case "VERY_BAD":
                return "Very Bad Deal - Significantly below market, walk away";
            default:
                return "Unable to grade - Insufficient data";
        }
    }

    /**
     * Get grade color for UI
     */
    public String getGradeColor(String grade) {
        switch (grade) {
            case "EXCELLENT":
                return "#28a745"; // Green
            case "GOOD":
                return "#20c997"; // Teal
            case "FAIR":
                return "#ffc107"; // Yellow
            case "BAD":
                return "#fd7e14"; // Orange
            case "VERY_BAD":
                return "#dc3545"; // Red
            default:
                return "#6c757d"; // Gray
        }
    }
}

