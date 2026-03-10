package com.mopo.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "platform_rate")
public class PlatformRate {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "platform")
    private String platform; // "Tubi", "Pluto TV", "Amazon Prime", etc.

    @Column(name = "rate_type")
    private String rateType; // "CPM", "FLAT_FEE", "REV_SHARE"

    @Column(name = "territory")
    private String territory; // "US", "UK", "DE", etc.

    @Column(name = "genre")
    private String genre; // "Horror", "Action", "Drama", etc. (null = all genres)

    @Column(name = "rate_value", precision = 10, scale = 2)
    private BigDecimal rateValue;

    @Column(name = "effective_date")
    private LocalDate effectiveDate;

    @Column(name = "source")
    private String source; // "CROWDSOURCED", "ESTIMATED", "PUBLIC_DATA"

    @Column(name = "data_points")
    private Integer dataPoints; // Number of data points used to calculate this rate

    public PlatformRate() {
        this.effectiveDate = LocalDate.now();
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getPlatform() {
        return platform;
    }

    public void setPlatform(String platform) {
        this.platform = platform;
    }

    public String getRateType() {
        return rateType;
    }

    public void setRateType(String rateType) {
        this.rateType = rateType;
    }

    public String getTerritory() {
        return territory;
    }

    public void setTerritory(String territory) {
        this.territory = territory;
    }

    public String getGenre() {
        return genre;
    }

    public void setGenre(String genre) {
        this.genre = genre;
    }

    public BigDecimal getRateValue() {
        return rateValue;
    }

    public void setRateValue(BigDecimal rateValue) {
        this.rateValue = rateValue;
    }

    public LocalDate getEffectiveDate() {
        return effectiveDate;
    }

    public void setEffectiveDate(LocalDate effectiveDate) {
        this.effectiveDate = effectiveDate;
    }

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public Integer getDataPoints() {
        return dataPoints;
    }

    public void setDataPoints(Integer dataPoints) {
        this.dataPoints = dataPoints;
    }
}

