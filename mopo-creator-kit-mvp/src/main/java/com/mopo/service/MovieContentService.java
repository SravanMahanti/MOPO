package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.MovieContent;
import com.mopo.entity.MovieContentPlatform;
import com.mopo.entity.MovieContentType;
import com.mopo.entity.User;
import com.mopo.repository.MovieContentRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.regex.Pattern;

/**
 * Creates MovieContent items (P2) with URL-shape validation.
 * YouTube items embed from the video key; Instagram items embed via Meta's
 * tokenless oEmbed — which only works for single public posts/Reels/IGTV
 * (/p/, /reel/, /tv/). Stories, profiles, feeds and hashtag URLs cannot be
 * embedded and are rejected here.
 */
@Service
public class MovieContentService {

    private static final Pattern INSTAGRAM_EMBEDDABLE =
            Pattern.compile("^https?://(www\\.)?instagram\\.com/(p|reel|tv)/[^/?#]+/?(\\?.*)?$",
                    Pattern.CASE_INSENSITIVE);

    private final MovieContentRepository movieContentRepository;

    public MovieContentService(MovieContentRepository movieContentRepository) {
        this.movieContentRepository = movieContentRepository;
    }

    public MovieContentPlatform platformFor(MovieContentType type) {
        return switch (type) {
            case INSTAGRAM_POST, INSTAGRAM_REEL -> MovieContentPlatform.INSTAGRAM;
            default -> MovieContentPlatform.YOUTUBE;
        };
    }

    public boolean isEmbeddableInstagramUrl(String url) {
        return url != null && INSTAGRAM_EMBEDDABLE.matcher(url.trim()).matches();
    }

    @Transactional
    public MovieContent createContent(Movie movie, MovieContentType type, String title,
                                      String url, String source, Integer durationSeconds,
                                      User addedBy, boolean verifiedActor) {
        if (movie == null) {
            throw new IllegalArgumentException("movie is required");
        }
        if (type == null) {
            throw new IllegalArgumentException("type is required");
        }
        if (title == null || title.isBlank()) {
            throw new IllegalArgumentException("title is required");
        }
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("url is required");
        }
        MovieContentPlatform platform = platformFor(type);
        if (platform == MovieContentPlatform.INSTAGRAM && !isEmbeddableInstagramUrl(url)) {
            throw new IllegalArgumentException(
                    "Instagram links must be a single public post, Reel or IGTV URL "
                    + "(instagram.com/p/…, /reel/… or /tv/…). Stories, profiles and feeds cannot be embedded.");
        }
        MovieContent content = new MovieContent();
        content.setMovie(movie);
        content.setType(type);
        content.setPlatform(platform);
        content.setTitle(title.trim());
        content.setUrl(url.trim());
        content.setSource(source);
        content.setDurationSeconds(durationSeconds);
        content.setAddedBy(addedBy);
        content.setVerifiedActor(verifiedActor);
        return movieContentRepository.save(content);
    }
}
