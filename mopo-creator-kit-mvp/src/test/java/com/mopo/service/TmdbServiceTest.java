package com.mopo.service;

import com.mopo.repository.MovieRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

/**
 * Unit tests for {@link TmdbService#getMovieVideos(int)} (P2): YouTube
 * only, official first then newest first, and an empty list (never an
 * exception) when TMDB is unconfigured or fails.
 */
@ExtendWith(MockitoExtension.class)
class TmdbServiceTest {

    @Mock
    private RestTemplate restTemplate;

    @Mock
    private MovieRepository movieRepository;

    private TmdbService tmdbService;

    @BeforeEach
    void setUp() {
        tmdbService = new TmdbService(restTemplate, movieRepository);
        ReflectionTestUtils.setField(tmdbService, "apiKey", "test-key");
        ReflectionTestUtils.setField(tmdbService, "baseUrl", "https://api.themoviedb.org/3");
    }

    private TmdbService.TmdbVideoItem item(String key, String name, String type,
                                           String site, boolean official, String publishedAt) {
        TmdbService.TmdbVideoItem item = new TmdbService.TmdbVideoItem();
        item.key = key;
        item.name = name;
        item.type = type;
        item.site = site;
        item.official = official;
        item.publishedAt = publishedAt;
        return item;
    }

    @Test
    void returnsYoutubeOnlyOfficialFirstThenNewest() {
        TmdbService.TmdbVideosResponse response = new TmdbService.TmdbVideosResponse();
        response.results = List.of(
                item("TEASERKEY1", "Teaser", "Teaser", "YouTube", false, "2026-01-02T00:00:00.000Z"),
                item("VIMEOKEY12", "Vimeo Cut", "Clip", "Vimeo", true, "2026-02-01T00:00:00.000Z"),
                item("TRAILERK12", "Official Trailer", "Trailer", "YouTube", true, "2026-01-01T00:00:00.000Z"),
                item("CLIPKEY123", "New Clip", "Clip", "YouTube", true, "2026-03-01T00:00:00.000Z"));

        when(restTemplate.getForObject(anyString(), eq(TmdbService.TmdbVideosResponse.class)))
                .thenReturn(response);

        List<TmdbService.TmdbVideo> videos = tmdbService.getMovieVideos(635);

        assertEquals(3, videos.size());
        assertEquals("CLIPKEY123", videos.get(0).getKey());
        assertEquals("TRAILERK12", videos.get(1).getKey());
        assertEquals("TEASERKEY1", videos.get(2).getKey());
        assertTrue(videos.stream().allMatch(v -> "YouTube".equals(v.getSite())));
    }

    @Test
    void returnsEmptyListWhenTmdbFails() {
        when(restTemplate.getForObject(anyString(), eq(TmdbService.TmdbVideosResponse.class)))
                .thenThrow(new RestClientException("TMDB down"));

        assertTrue(tmdbService.getMovieVideos(635).isEmpty());
    }

    @Test
    void returnsEmptyListWhenUnconfigured() {
        ReflectionTestUtils.setField(tmdbService, "apiKey", "");

        assertTrue(tmdbService.getMovieVideos(635).isEmpty());
    }
}
