package com.mopo.entity;

import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Column;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.LocalDate;
import java.math.BigDecimal;

@Entity
@Table(name = "movie", uniqueConstraints = @UniqueConstraint(name = "uk_movie_tmdb_id", columnNames = "tmdb_id"))
public class Movie {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String title;

    @Column(length = 2000)
    private String description;

    private String posterUrl;
    private String trailerUrl;
    private String genre;
    private String language;
    /** TMDB original language, ISO 639-1 code (e.g. "te" for Telugu). */
    private String originalLanguage;
    private String director;
    private String producer;

    @Column(name = "movie_cast", length = 1000)
    private String cast;

    private LocalDate releaseDate;
    private Integer runtimeMinutes;
    private String certification; // U, UA, A etc.

    private BigDecimal budget;

    private String bannerUrl;

    private Integer tmdbId;
    private String imdbId;

    @Column(length = 500)
    private String tagline;

    private BigDecimal revenue;
    private Double popularity;
    private Double tmdbRating;
    private Integer tmdbVoteCount;

    // ---- Two-tier catalog (V45) ----
    // "display": poster/rich record, shown on dashboard/discover/rails/
    // recommendations. "context_only": old/poster-less/basic record (CC0
    // Wikidata) — excluded from dashboard/rails/recommendations but visible
    // in search. "hidden": excluded everywhere.
    public static final String TIER_DISPLAY = "display";
    public static final String TIER_CONTEXT_ONLY = "context_only";
    public static final String TIER_HIDDEN = "hidden";

    @Column(name = "visibility_tier", nullable = false, length = 20)
    private String visibilityTier = TIER_DISPLAY;

    /** 0..1 richness/quality of this catalog record (poster, metadata depth). */
    private Double qualityScore;

    /** 0..1 confidence that this record is a real, correctly-merged film. */
    private Double confidenceScore;

    /** Where this record came from, e.g. "tmdb", "wikidata". */
    @Column(length = 50)
    private String catalogSource;

    /** License of the catalog data, e.g. "CC0" for Wikidata-sourced rows. */
    @Column(length = 100)
    private String catalogLicense;

    /** Wikidata QID (e.g. "Q12345") when this record is linked to Wikidata. */
    @Column(length = 32)
    private String wikidataQid;

    /** Alternate titles (transliterations, working titles), one per line or comma-separated. Searchable. */
    @Column(columnDefinition = "TEXT")
    private String titleAliases;

    /**
     * Free-text context for AI grounding. CC0 / user-generated content ONLY —
     * never copy a TMDB overview in here (TMDB terms forbid AI/ML use).
     */
    @Column(columnDefinition = "TEXT")
    private String contextText;

    /** 0..1 confidence in {@link #originalLanguage} (lower for inferred values). */
    private Double originalLanguageConfidence;

    /** e.g. "released", "announced", "unreleased", "certified_unreleased". */
    @Column(length = 30)
    private String releaseStatus;

    public Movie() {
    }

    public Movie(String title, String description, String posterUrl, LocalDate releaseDate) {
        this.title = title;
        this.description = description;
        this.posterUrl = posterUrl;
        this.releaseDate = releaseDate;
    }

    // Getters and Setters
    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getPosterUrl() {
        return posterUrl;
    }

    public void setPosterUrl(String posterUrl) {
        this.posterUrl = posterUrl;
    }

    public String getTrailerUrl() {
        return trailerUrl;
    }

    public void setTrailerUrl(String trailerUrl) {
        this.trailerUrl = trailerUrl;
    }

    public String getGenre() {
        return genre;
    }

    public void setGenre(String genre) {
        this.genre = genre;
    }

    public String getLanguage() {
        return language;
    }

    public void setLanguage(String language) {
        this.language = language;
    }

    public String getOriginalLanguage() {
        return originalLanguage;
    }

    public void setOriginalLanguage(String originalLanguage) {
        this.originalLanguage = originalLanguage;
    }

    public String getDirector() {
        return director;
    }

    public void setDirector(String director) {
        this.director = director;
    }

    public String getProducer() {
        return producer;
    }

    public void setProducer(String producer) {
        this.producer = producer;
    }

    public String getCast() {
        return cast;
    }

    public void setCast(String cast) {
        this.cast = cast;
    }

    public LocalDate getReleaseDate() {
        return releaseDate;
    }

    public void setReleaseDate(LocalDate releaseDate) {
        this.releaseDate = releaseDate;
    }

    public Integer getRuntimeMinutes() {
        return runtimeMinutes;
    }

    public void setRuntimeMinutes(Integer runtimeMinutes) {
        this.runtimeMinutes = runtimeMinutes;
    }

    public String getCertification() {
        return certification;
    }

    public void setCertification(String certification) {
        this.certification = certification;
    }

    public BigDecimal getBudget() {
        return budget;
    }

    public void setBudget(BigDecimal budget) {
        this.budget = budget;
    }

    public String getBannerUrl() {
        return bannerUrl;
    }

    public void setBannerUrl(String bannerUrl) {
        this.bannerUrl = bannerUrl;
    }

    public Integer getTmdbId() {
        return tmdbId;
    }

    public void setTmdbId(Integer tmdbId) {
        this.tmdbId = tmdbId;
    }

    public String getImdbId() {
        return imdbId;
    }

    public void setImdbId(String imdbId) {
        this.imdbId = imdbId;
    }

    public String getTagline() {
        return tagline;
    }

    public void setTagline(String tagline) {
        this.tagline = tagline;
    }

    public BigDecimal getRevenue() {
        return revenue;
    }

    public void setRevenue(BigDecimal revenue) {
        this.revenue = revenue;
    }

    public Double getPopularity() {
        return popularity;
    }

    public void setPopularity(Double popularity) {
        this.popularity = popularity;
    }

    public Double getTmdbRating() {
        return tmdbRating;
    }

    public void setTmdbRating(Double tmdbRating) {
        this.tmdbRating = tmdbRating;
    }

    public Integer getTmdbVoteCount() {
        return tmdbVoteCount;
    }

    public void setTmdbVoteCount(Integer tmdbVoteCount) {
        this.tmdbVoteCount = tmdbVoteCount;
    }

    public String getVisibilityTier() {
        return visibilityTier;
    }

    public void setVisibilityTier(String visibilityTier) {
        this.visibilityTier = visibilityTier;
    }

    public Double getQualityScore() {
        return qualityScore;
    }

    public void setQualityScore(Double qualityScore) {
        this.qualityScore = qualityScore;
    }

    public Double getConfidenceScore() {
        return confidenceScore;
    }

    public void setConfidenceScore(Double confidenceScore) {
        this.confidenceScore = confidenceScore;
    }

    public String getCatalogSource() {
        return catalogSource;
    }

    public void setCatalogSource(String catalogSource) {
        this.catalogSource = catalogSource;
    }

    public String getCatalogLicense() {
        return catalogLicense;
    }

    public void setCatalogLicense(String catalogLicense) {
        this.catalogLicense = catalogLicense;
    }

    public String getWikidataQid() {
        return wikidataQid;
    }

    public void setWikidataQid(String wikidataQid) {
        this.wikidataQid = wikidataQid;
    }

    public String getTitleAliases() {
        return titleAliases;
    }

    public void setTitleAliases(String titleAliases) {
        this.titleAliases = titleAliases;
    }

    public String getContextText() {
        return contextText;
    }

    public void setContextText(String contextText) {
        this.contextText = contextText;
    }

    public Double getOriginalLanguageConfidence() {
        return originalLanguageConfidence;
    }

    public void setOriginalLanguageConfidence(Double originalLanguageConfidence) {
        this.originalLanguageConfidence = originalLanguageConfidence;
    }

    public String getReleaseStatus() {
        return releaseStatus;
    }

    public void setReleaseStatus(String releaseStatus) {
        this.releaseStatus = releaseStatus;
    }
}
