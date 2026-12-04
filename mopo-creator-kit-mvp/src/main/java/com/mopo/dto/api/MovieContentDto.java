package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.mopo.entity.MovieContent;
import com.mopo.util.YoutubeKeyExtractor;

import java.time.LocalDateTime;

@JsonInclude(JsonInclude.Include.NON_NULL)
public class MovieContentDto {
    private Long id;
    private Long movieId;
    private String movieTitle;
    private String type;
    private String platform;
    private String title;
    private String url;
    /** YouTube video key for YOUTUBE items (thumbnail/embed); null for Instagram. */
    private String youtubeKey;
    private String source;
    private Integer durationSeconds;
    private Long addedById;
    private String addedByName;
    private boolean verifiedActor;
    private LocalDateTime createdAt;

    public static MovieContentDto from(MovieContent content) {
        MovieContentDto dto = new MovieContentDto();
        dto.id = content.getId();
        if (content.getMovie() != null) {
            dto.movieId = content.getMovie().getId();
            dto.movieTitle = content.getMovie().getTitle();
        }
        dto.type = content.getType() != null ? content.getType().name() : null;
        dto.platform = content.getPlatform() != null ? content.getPlatform().name() : null;
        dto.title = content.getTitle();
        dto.url = content.getUrl();
        dto.youtubeKey = content.getPlatform() == com.mopo.entity.MovieContentPlatform.YOUTUBE
                ? YoutubeKeyExtractor.extract(content.getUrl()) : null;
        dto.source = content.getSource();
        dto.durationSeconds = content.getDurationSeconds();
        if (content.getAddedBy() != null) {
            dto.addedById = content.getAddedBy().getId();
            dto.addedByName = content.getAddedBy().getName();
        }
        dto.verifiedActor = content.isVerifiedActor();
        dto.createdAt = content.getCreatedAt();
        return dto;
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }
    public Long getMovieId() { return movieId; }
    public void setMovieId(Long movieId) { this.movieId = movieId; }
    public String getMovieTitle() { return movieTitle; }
    public void setMovieTitle(String movieTitle) { this.movieTitle = movieTitle; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public String getPlatform() { return platform; }
    public void setPlatform(String platform) { this.platform = platform; }
    public String getTitle() { return title; }
    public void setTitle(String title) { this.title = title; }
    public String getUrl() { return url; }
    public void setUrl(String url) { this.url = url; }
    public String getYoutubeKey() { return youtubeKey; }
    public void setYoutubeKey(String youtubeKey) { this.youtubeKey = youtubeKey; }
    public String getSource() { return source; }
    public void setSource(String source) { this.source = source; }
    public Integer getDurationSeconds() { return durationSeconds; }
    public void setDurationSeconds(Integer durationSeconds) { this.durationSeconds = durationSeconds; }
    public Long getAddedById() { return addedById; }
    public void setAddedById(Long addedById) { this.addedById = addedById; }
    public String getAddedByName() { return addedByName; }
    public void setAddedByName(String addedByName) { this.addedByName = addedByName; }
    public boolean isVerifiedActor() { return verifiedActor; }
    public void setVerifiedActor(boolean verifiedActor) { this.verifiedActor = verifiedActor; }
    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }
}
