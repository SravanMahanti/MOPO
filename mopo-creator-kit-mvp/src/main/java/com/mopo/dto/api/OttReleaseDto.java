package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.OttRelease;
import java.time.LocalDate;

/**
 * One title on one platform in the OTT releases response. {@code movieId}
 * and {@code posterUrl} are present only when the title matched a movie
 * in MOPO's catalog; unmatched titles still render (title, platform and
 * date are the curated facts) with no poster and no link.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OttReleaseDto {
    private String title;
    private String platform;
    private LocalDate ottReleaseDate;
    private String origin;
    private Long movieId;
    private String posterUrl;
    private String genre;
    private Integer runtimeMinutes;
    private Double tmdbRating;
    private String source;

    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public LocalDate getOttReleaseDate() { return ottReleaseDate; }
    public void setOttReleaseDate(LocalDate ottReleaseDate) { this.ottReleaseDate = ottReleaseDate; }
    public String getOrigin() { return origin; }
    public void setOrigin(String origin) { this.origin = origin; }
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getPosterUrl() { return posterUrl; }
    public void setPosterUrl(String posterUrl) { this.posterUrl = posterUrl; }
    public String getGenre() { return genre; }
    public void setGenre(String genre) { this.genre = genre; }
    public Integer getRuntimeMinutes() { return runtimeMinutes; }
    public void setRuntimeMinutes(Integer runtimeMinutes) { this.runtimeMinutes = runtimeMinutes; }
    public Double getTmdbRating() { return tmdbRating; }
    public void setTmdbRating(Double tmdbRating) { this.tmdbRating = tmdbRating; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }

    public static OttReleaseDto fromManual(OttRelease row) {
        OttReleaseDto dto = new OttReleaseDto();
        dto.title = row.getTitle();
        dto.platform = row.getPlatform();
        dto.ottReleaseDate = row.getOttReleaseDate();
        dto.origin = row.getOrigin() == OttRelease.Origin.DUBBED ? "DUBBED" : "ORIGINAL";
        dto.source = "MANUAL";
        return dto;
    }
}
