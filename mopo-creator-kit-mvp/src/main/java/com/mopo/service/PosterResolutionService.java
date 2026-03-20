package com.mopo.service;

import com.mopo.entity.Campaign;
import com.mopo.entity.Movie;
import com.mopo.entity.Promotion;
import org.springframework.stereotype.Service;

/**
 * Resolves poster images for campaigns and promotions: custom URL → linked movie poster → TMDB by title → neutral fallback.
 */
@Service
public class PosterResolutionService {

    public static final String FALLBACK_POSTER_PATH = "/img/campaign-poster-fallback.svg";

    private final TmdbService tmdbService;

    public PosterResolutionService(TmdbService tmdbService) {
        this.tmdbService = tmdbService;
    }

    /**
     * Prefer campaign.imageUrl; then linked {@link Movie#getPosterUrl()}; then TMDB search (movie title, then campaign title).
     */
    public String resolveCampaignPoster(Campaign campaign) {
        if (campaign == null) {
            return FALLBACK_POSTER_PATH;
        }
        String custom = campaign.getImageUrl();
        if (custom != null && !custom.isBlank()) {
            return custom.trim();
        }
        Movie movie = campaign.getMovie();
        if (movie != null) {
            String poster = movie.getPosterUrl();
            if (poster != null && !poster.isBlank()) {
                return poster.trim();
            }
            if (tmdbService.isConfigured() && movie.getTitle() != null && !movie.getTitle().isBlank()) {
                return tmdbService.findPosterUrlForTitle(movie.getTitle())
                        .orElseGet(() -> tmdbService.findPosterUrlForTitle(campaign.getTitle())
                                .orElse(FALLBACK_POSTER_PATH));
            }
        }
        if (tmdbService.isConfigured() && campaign.getTitle() != null && !campaign.getTitle().isBlank()) {
            return tmdbService.findPosterUrlForTitle(campaign.getTitle()).orElse(FALLBACK_POSTER_PATH);
        }
        return FALLBACK_POSTER_PATH;
    }

    /**
     * Prefer promotion.imageUrl; then TMDB search by promotion title.
     */
    public String resolvePromotionPoster(Promotion promotion) {
        if (promotion == null) {
            return FALLBACK_POSTER_PATH;
        }
        String custom = promotion.getImageUrl();
        if (custom != null && !custom.isBlank()) {
            return custom.trim();
        }
        if (tmdbService.isConfigured() && promotion.getTitle() != null && !promotion.getTitle().isBlank()) {
            return tmdbService.findPosterUrlForTitle(promotion.getTitle()).orElse(FALLBACK_POSTER_PATH);
        }
        return FALLBACK_POSTER_PATH;
    }
}
