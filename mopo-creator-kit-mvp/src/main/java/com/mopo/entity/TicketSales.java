package com.mopo.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.math.BigDecimal;

@Entity
public class TicketSales {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;
    
    @ManyToOne
    @JoinColumn(name = "theatre_id")
    private Theatre theatre;
    
    private LocalDate salesDate;
    
    // Ticket counts by category
    private Integer regularTickets;
    private Integer premiumTickets;
    private Integer vipTickets;
    private Integer childTickets;
    private Integer seniorTickets;
    
    // Revenue breakdown
    private BigDecimal regularRevenue;
    private BigDecimal premiumRevenue;
    private BigDecimal vipRevenue;
    private BigDecimal childRevenue;
    private BigDecimal seniorRevenue;
    
    // Totals
    private Integer totalTickets;
    private BigDecimal grossRevenue;
    private BigDecimal netRevenue; // After theatre share
    
    // Show information
    private Integer numberOfShows;
    private Double occupancyPercentage;
    
    // Timestamp
    private LocalDateTime reportedAt;

    public TicketSales() {
        this.reportedAt = LocalDateTime.now();
        this.regularTickets = 0;
        this.premiumTickets = 0;
        this.vipTickets = 0;
        this.childTickets = 0;
        this.seniorTickets = 0;
        this.regularRevenue = BigDecimal.ZERO;
        this.premiumRevenue = BigDecimal.ZERO;
        this.vipRevenue = BigDecimal.ZERO;
        this.childRevenue = BigDecimal.ZERO;
        this.seniorRevenue = BigDecimal.ZERO;
        this.totalTickets = 0;
        this.grossRevenue = BigDecimal.ZERO;
        this.netRevenue = BigDecimal.ZERO;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public Movie getMovie() {
        return movie;
    }

    public void setMovie(Movie movie) {
        this.movie = movie;
    }

    public Theatre getTheatre() {
        return theatre;
    }

    public void setTheatre(Theatre theatre) {
        this.theatre = theatre;
    }

    public LocalDate getSalesDate() {
        return salesDate;
    }

    public void setSalesDate(LocalDate salesDate) {
        this.salesDate = salesDate;
    }

    public Integer getRegularTickets() {
        return regularTickets;
    }

    public void setRegularTickets(Integer regularTickets) {
        this.regularTickets = regularTickets;
    }

    public Integer getPremiumTickets() {
        return premiumTickets;
    }

    public void setPremiumTickets(Integer premiumTickets) {
        this.premiumTickets = premiumTickets;
    }

    public Integer getVipTickets() {
        return vipTickets;
    }

    public void setVipTickets(Integer vipTickets) {
        this.vipTickets = vipTickets;
    }

    public Integer getChildTickets() {
        return childTickets;
    }

    public void setChildTickets(Integer childTickets) {
        this.childTickets = childTickets;
    }

    public Integer getSeniorTickets() {
        return seniorTickets;
    }

    public void setSeniorTickets(Integer seniorTickets) {
        this.seniorTickets = seniorTickets;
    }

    public BigDecimal getRegularRevenue() {
        return regularRevenue;
    }

    public void setRegularRevenue(BigDecimal regularRevenue) {
        this.regularRevenue = regularRevenue;
    }

    public BigDecimal getPremiumRevenue() {
        return premiumRevenue;
    }

    public void setPremiumRevenue(BigDecimal premiumRevenue) {
        this.premiumRevenue = premiumRevenue;
    }

    public BigDecimal getVipRevenue() {
        return vipRevenue;
    }

    public void setVipRevenue(BigDecimal vipRevenue) {
        this.vipRevenue = vipRevenue;
    }

    public BigDecimal getChildRevenue() {
        return childRevenue;
    }

    public void setChildRevenue(BigDecimal childRevenue) {
        this.childRevenue = childRevenue;
    }

    public BigDecimal getSeniorRevenue() {
        return seniorRevenue;
    }

    public void setSeniorRevenue(BigDecimal seniorRevenue) {
        this.seniorRevenue = seniorRevenue;
    }

    public Integer getTotalTickets() {
        return totalTickets;
    }

    public void setTotalTickets(Integer totalTickets) {
        this.totalTickets = totalTickets;
    }

    public BigDecimal getGrossRevenue() {
        return grossRevenue;
    }

    public void setGrossRevenue(BigDecimal grossRevenue) {
        this.grossRevenue = grossRevenue;
    }

    public BigDecimal getNetRevenue() {
        return netRevenue;
    }

    public void setNetRevenue(BigDecimal netRevenue) {
        this.netRevenue = netRevenue;
    }

    public Integer getNumberOfShows() {
        return numberOfShows;
    }

    public void setNumberOfShows(Integer numberOfShows) {
        this.numberOfShows = numberOfShows;
    }

    public Double getOccupancyPercentage() {
        return occupancyPercentage;
    }

    public void setOccupancyPercentage(Double occupancyPercentage) {
        this.occupancyPercentage = occupancyPercentage;
    }

    public LocalDateTime getReportedAt() {
        return reportedAt;
    }

    public void setReportedAt(LocalDateTime reportedAt) {
        this.reportedAt = reportedAt;
    }
}
