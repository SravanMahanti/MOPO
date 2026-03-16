package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.Movie;
import java.time.LocalDate;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class MovieDto {
    private Long id;
    private String title;
    private String description;
    private String posterUrl;
    private String trailerUrl;
    private String genre;
    private String language;
    private String director;
    private String cast;
    private LocalDate releaseDate;
    private Integer runtimeMinutes;
    private String certification;
    private String bannerUrl;
    private String tagline;
    private Double tmdbRating;
    private Integer tmdbVoteCount;
    private Double popularity;
    private Boolean isFavorited;
    private Boolean isInWatchlist;

    public static MovieDto from(Movie movie) {
        MovieDto dto = new MovieDto();
        dto.id = movie.getId();
        dto.title = movie.getTitle();
        dto.description = movie.getDescription();
        dto.posterUrl = movie.getPosterUrl();
        dto.trailerUrl = movie.getTrailerUrl();
        dto.genre = movie.getGenre();
        dto.language = movie.getLanguage();
        dto.director = movie.getDirector();
        dto.cast = movie.getCast();
        dto.releaseDate = movie.getReleaseDate();
        dto.runtimeMinutes = movie.getRuntimeMinutes();
        dto.certification = movie.getCertification();
        dto.bannerUrl = movie.getBannerUrl();
        dto.tagline = movie.getTagline();
        dto.tmdbRating = movie.getTmdbRating();
        dto.tmdbVoteCount = movie.getTmdbVoteCount();
        dto.popularity = movie.getPopularity();
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getDescription() { return description; }
    public void setDescription(String description) { this.description = description; }
    public String getPosterUrl() { return posterUrl; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    public String getTrailerUrl() { return trailerUrl; }
    public void setTrailerUrl(String trailerUrl) { this.trailerUrl = trailerUrl; }
    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }
    public String getLanguage() { return language; }
    public void setLanguage(String language) { this.language = language; }
    public String getDirector() { return director; }
    public void setDirector(String director) { this.director = director; }
    public String getCast() { return cast; }
    public void setCast(String cast) { this.cast = cast; }
    public LocalDate getReleaseDate() { return releaseDate; }
    public void setReleaseDate(LocalDate releaseDate) { this.releaseDate = releaseDate; }
    public Integer getRuntimeMinutes() { return runtimeMinutes; }
    public void setRuntimeMinutes(Integer runtimeMinutes) { this.runtimeMinutes = runtimeMinutes; }
    public String getCertification() { return certification; }
    public void setCertification(String certification) { this.certification = certification; }
    public String getBannerUrl() { return bannerUrl; }
    public void setBannerUrl(String bannerUrl) { this.bannerUrl = bannerUrl; }
    public String getTagline() { return tagline; }
    public void setTagline(String tagline) { this.tagline = tagline; }
    public Double getTmdbRating() { return tmdbRating; }
    public void setTmdbRating(Double tmdbRating) { this.tmdbRating = tmdbRating; }
    public Integer getTmdbVoteCount() { return tmdbVoteCount; }
    public void setTmdbVoteCount(Integer tmdbVoteCount) { this.tmdbVoteCount = tmdbVoteCount; }
    public Double getPopularity() { return popularity; }
    public void setPopularity(Double popularity) { this.popularity = popularity; }
    public Boolean getIsFavorited() { return isFavorited; }
    public void setIsFavorited(Boolean isFavorited) { this.isFavorited = isFavorited; }
    public Boolean getIsInWatchlist() { return isInWatchlist; }
    public void setIsInWatchlist(Boolean isInWatchlist) { this.isInWatchlist = isInWatchlist; }
}
