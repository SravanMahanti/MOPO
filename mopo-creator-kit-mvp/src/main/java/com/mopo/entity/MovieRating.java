package com.mopo.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Column;
import java.time.LocalDateTime;

@Entity
public class MovieRating {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    
    @ManyToOne
    @JoinColumn(name = "movie_id")
    private Movie movie;
    
    private String source; // IMDb, Rotten Tomatoes, BookMyShow, etc.
    private String sourceUrl;
    
    private Double rating; // Normalized to 0-10 scale
    private String originalRating; // Original format like "8.5/10" or "95%"
    
    private Integer totalReviews;
    private Integer totalRatings;
    
    @Column(length = 2000)
    private String summary; // Brief summary of reviews
    
    private String sentiment; // POSITIVE, MIXED, NEGATIVE
    
    // Trending info
    private Boolean isTrending;
    private Integer trendingRank;
    
    // Social media metrics
    private Long socialMentions;
    private String socialSentiment;
    
    private LocalDateTime fetchedAt;
    private LocalDateTime lastUpdatedAt;

    public MovieRating() {
        this.fetchedAt = LocalDateTime.now();
        this.lastUpdatedAt = LocalDateTime.now();
    }

    public MovieRating(Movie movie, String source, Double rating) {
        this.movie = movie;
        this.source = source;
        this.rating = rating;
        this.fetchedAt = LocalDateTime.now();
        this.lastUpdatedAt = LocalDateTime.now();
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

    public String getSource() {
        return source;
    }

    public void setSource(String source) {
        this.source = source;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }

    public Double getRating() {
        return rating;
    }

    public void setRating(Double rating) {
        this.rating = rating;
    }

    public String getOriginalRating() {
        return originalRating;
    }

    public void setOriginalRating(String originalRating) {
        this.originalRating = originalRating;
    }

    public Integer getTotalReviews() {
        return totalReviews;
    }

    public void setTotalReviews(Integer totalReviews) {
        this.totalReviews = totalReviews;
    }

    public Integer getTotalRatings() {
        return totalRatings;
    }

    public void setTotalRatings(Integer totalRatings) {
        this.totalRatings = totalRatings;
    }

    public String getSummary() {
        return summary;
    }

    public void setSummary(String summary) {
        this.summary = summary;
    }

    public String getSentiment() {
        return sentiment;
    }

    public void setSentiment(String sentiment) {
        this.sentiment = sentiment;
    }

    public Boolean getIsTrending() {
        return isTrending;
    }

    public void setIsTrending(Boolean isTrending) {
        this.isTrending = isTrending;
    }

    public Integer getTrendingRank() {
        return trendingRank;
    }

    public void setTrendingRank(Integer trendingRank) {
        this.trendingRank = trendingRank;
    }

    public Long getSocialMentions() {
        return socialMentions;
    }

    public void setSocialMentions(Long socialMentions) {
        this.socialMentions = socialMentions;
    }

    public String getSocialSentiment() {
        return socialSentiment;
    }

    public void setSocialSentiment(String socialSentiment) {
        this.socialSentiment = socialSentiment;
    }

    public LocalDateTime getFetchedAt() {
        return fetchedAt;
    }

    public void setFetchedAt(LocalDateTime fetchedAt) {
        this.fetchedAt = fetchedAt;
    }

    public LocalDateTime getLastUpdatedAt() {
        return lastUpdatedAt;
    }

    public void setLastUpdatedAt(LocalDateTime lastUpdatedAt) {
        this.lastUpdatedAt = lastUpdatedAt;
    }
}
