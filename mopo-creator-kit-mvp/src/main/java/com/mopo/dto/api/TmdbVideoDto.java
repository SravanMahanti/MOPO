package com.mopo.dto.api;

import com.mopo.service.TmdbService;

/**
 * One official TMDB video for a movie (P2 GET /api/v1/movies/{movieId}/videos).
 * YouTube only — TMDB also lists other sites, but MOPO embeds YouTube.
 * The frontend builds thumbnails from https://i.ytimg.com/vi/{key}/hqdefault.jpg
 * and embeds from https://youtube.com/embed/{key}?autoplay=1.
 */
public class TmdbVideoDto {
    private String key;
    private String name;
    private String type;
    private boolean official;
    private String publishedAt;
    private String site;

    public static TmdbVideoDto from(TmdbService.TmdbVideo video) {
        TmdbVideoDto dto = new TmdbVideoDto();
        dto.key = video.getKey();
        dto.name = video.getName();
        dto.type = video.getType();
        dto.official = video.isOfficial();
        dto.publishedAt = video.getPublishedAt();
        dto.site = video.getSite();
        return dto;
    }

    public String getKey() { return key; }
    public void setKey(String key) { this.key = key; }
    public String getName() { return name; }
    public void setName(String name) { this.name = name; }
    public String getType() { return type; }
    public void setType(String type) { this.type = type; }
    public boolean isOfficial() { return official; }
    public void setOfficial(boolean official) { this.official = official; }
    public String getPublishedAt() { return publishedAt; }
    public void setPublishedAt(String publishedAt) { this.publishedAt = publishedAt; }
    public String getSite() { return site; }
    public void setSite(String site) { this.site = site; }
}
