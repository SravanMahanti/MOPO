package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TicketSalesRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * A second import of the same TMDB id must insert only one row — guarded by
 * the pre-save existence check and the unique constraint on
 * {@code movie.tmdb_id} (migration V33). HTTP is mocked — no live TMDB calls.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MovieDedupeTest {

    @Autowired
    private MovieDataPipelineService pipeline;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @MockBean(name = "restTemplate")
    private RestTemplate restTemplate;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        movieRatingRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRepository.deleteAll();
        ReflectionTestUtils.setField(pipeline, "apiKey", "test-key");
    }

    @Test
    void secondImportOfSameTmdbIdInsertsOneRow() {
        MovieDataPipelineService.TmdbMovieResponse detail = new MovieDataPipelineService.TmdbMovieResponse();
        detail.id = 500;
        detail.title = "Dedupe Movie";
        detail.overview = "Imported once, not twice.";
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class)))
                .thenReturn(detail);
        MovieDataPipelineService.RegionConfig region =
                new MovieDataPipelineService.RegionConfig("US", "en-US", "United States");

        Optional<Movie> first = pipeline.importMovieFromTmdb(500, region);
        Optional<Movie> second = pipeline.importMovieFromTmdb(500, region);

        assertTrue(first.isPresent());
        assertTrue(second.isPresent());
        assertEquals(first.get().getId(), second.get().getId(),
                "The second import returns the existing row");
        assertEquals(1, movieRepository.findAllByTmdbIdIn(List.of(500)).size(),
                "Exactly one row exists for tmdbId 500");
        verify(restTemplate, times(1)).getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class));
    }

    @Test
    void importUsesSingleDetailsCallWithCreditsAppended() {
        MovieDataPipelineService.TmdbMovieResponse detail = new MovieDataPipelineService.TmdbMovieResponse();
        detail.id = 501;
        detail.title = "Single Call Movie";
        MovieDataPipelineService.TmdbCreditsResponse credits = new MovieDataPipelineService.TmdbCreditsResponse();
        MovieDataPipelineService.TmdbCastMember cast = new MovieDataPipelineService.TmdbCastMember();
        cast.name = "Lead Actor";
        credits.cast = List.of(cast);
        detail.credits = credits;
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class)))
                .thenReturn(detail);
        MovieDataPipelineService.RegionConfig region =
                new MovieDataPipelineService.RegionConfig("US", "en-US", "United States");

        Optional<Movie> imported = pipeline.importMovieFromTmdb(501, region);

        assertTrue(imported.isPresent());
        assertEquals("Lead Actor", imported.get().getCast(),
                "Credits arrive in the same details call via append_to_response=credits");
        verify(restTemplate, times(1)).getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class));
    }
}
