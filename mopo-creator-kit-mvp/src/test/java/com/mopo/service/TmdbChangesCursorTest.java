package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.TmdbSyncCursor;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TicketSalesRepository;
import com.mopo.repository.TmdbSyncCursorRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.HttpStatus;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Cursor persistence + resume-after-failure for the TMDB {@code /movie/changes}
 * delta sync. HTTP is mocked ({@link MockBean} RestTemplate) — no live TMDB calls.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TmdbChangesCursorTest {

    @Autowired
    private MovieDataPipelineService pipeline;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TmdbSyncCursorRepository cursorRepository;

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
        cursorRepository.deleteAll();
        ReflectionTestUtils.setField(pipeline, "apiKey", "test-key");
    }

    private MovieDataPipelineService.TmdbChangesItem changeItem(int tmdbId) {
        MovieDataPipelineService.TmdbChangesItem item = new MovieDataPipelineService.TmdbChangesItem();
        item.id = tmdbId;
        item.adult = false;
        return item;
    }

    private MovieDataPipelineService.TmdbChangesResponse changesPage(
            List<MovieDataPipelineService.TmdbChangesItem> items, int page, int totalPages) {
        MovieDataPipelineService.TmdbChangesResponse response = new MovieDataPipelineService.TmdbChangesResponse();
        response.results = items;
        response.page = page;
        response.totalPages = totalPages;
        return response;
    }

    private MovieDataPipelineService.TmdbMovieResponse detail(int tmdbId, String title) {
        MovieDataPipelineService.TmdbMovieResponse response = new MovieDataPipelineService.TmdbMovieResponse();
        response.id = tmdbId;
        response.title = title;
        return response;
    }

    private Movie savedMovie(int tmdbId, String title) {
        Movie movie = new Movie();
        movie.setTmdbId(tmdbId);
        movie.setTitle(title);
        return movieRepository.save(movie);
    }

    @Test
    void cursorPersistsAfterEachPageAndResumesAfterMidStreamFailure() {
        savedMovie(100, "Old Title 100");
        savedMovie(200, "Old Title 200");
        LocalDate expectedStart = LocalDate.now().minusDays(14);

        MovieDataPipelineService.TmdbChangesResponse page1 =
                changesPage(List.of(changeItem(100), changeItem(999)), 1, 2);
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbChangesResponse.class)))
                .thenReturn(page1)
                .thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR))
                .thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR))
                .thenThrow(new HttpServerErrorException(HttpStatus.INTERNAL_SERVER_ERROR));
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class)))
                .thenReturn(detail(100, "Refreshed Title 100"));

        // Run 1: page 1 succeeds (100 refreshed, unknown 999 skipped), page 2 fails after retries.
        int updatedFirstRun = pipeline.deltaUpdateMovies();

        assertEquals(1, updatedFirstRun, "Only the known movie on page 1 is refreshed");
        assertEquals("Refreshed Title 100",
                movieRepository.findFirstByTmdbIdOrderByIdAsc(100).orElseThrow().getTitle());
        TmdbSyncCursor cursorAfterFailure = cursorRepository.findById(TmdbSyncCursor.SINGLETON_ID).orElseThrow();
        assertEquals(expectedStart, cursorAfterFailure.getLastChangeDate(),
                "Cursor keeps the window start date after the failed page");
        assertEquals(1, cursorAfterFailure.getLastPage(),
                "Cursor stays at the last successful page (1), so the next run resumes at page 2");

        // Run 2: resume — page 2 succeeds and completes the window.
        MovieDataPipelineService.TmdbChangesResponse page2 =
                changesPage(List.of(changeItem(200)), 2, 2);
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbChangesResponse.class)))
                .thenReturn(page2);
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbMovieResponse.class)))
                .thenReturn(detail(200, "Refreshed Title 200"));

        int updatedSecondRun = pipeline.deltaUpdateMovies();

        assertEquals(1, updatedSecondRun);
        assertEquals("Refreshed Title 200",
                movieRepository.findFirstByTmdbIdOrderByIdAsc(200).orElseThrow().getTitle());

        // The resumed run must not re-fetch page 1: exactly one page=1 call
        // across both runs (run 1), and page 2 was fetched in both runs
        // (3 failed attempts in run 1 + 1 success in run 2).
        ArgumentCaptor<String> urlCaptor = ArgumentCaptor.forClass(String.class);
        verify(restTemplate, times(5)).getForObject(urlCaptor.capture(),
                eq(MovieDataPipelineService.TmdbChangesResponse.class));
        long page1Calls = urlCaptor.getAllValues().stream().filter(u -> u.contains("page=1")).count();
        long page2Calls = urlCaptor.getAllValues().stream().filter(u -> u.contains("page=2")).count();
        assertEquals(1, page1Calls, "Page 1 is fetched once — the resumed run starts at page 2");
        assertEquals(4, page2Calls, "Page 2: 3 failed attempts in run 1 + 1 success in run 2");
        TmdbSyncCursor cursorAfterSuccess = cursorRepository.findById(TmdbSyncCursor.SINGLETON_ID).orElseThrow();
        assertEquals(LocalDate.now(), cursorAfterSuccess.getLastChangeDate(),
                "A completed window advances the cursor to the end date");
        assertEquals(0, cursorAfterSuccess.getLastPage(),
                "A completed window resets the page so the next run starts fresh");
    }

    @Test
    void deltaUpdateReturnsZeroWhenNotConfigured() {
        ReflectionTestUtils.setField(pipeline, "apiKey", "");
        assertEquals(0, pipeline.deltaUpdateMovies());
        assertTrue(cursorRepository.findById(TmdbSyncCursor.SINGLETON_ID).isEmpty(),
                "No cursor is written when TMDB is not configured");
    }

    @Test
    void refreshSkipsUnknownIdsAndDoesNotImportCatalogue() {
        // No local movies at all: the changes feed must not import anything.
        MovieDataPipelineService.TmdbChangesResponse page =
                changesPage(List.of(changeItem(777)), 1, 1);
        when(restTemplate.getForObject(anyString(), eq(MovieDataPipelineService.TmdbChangesResponse.class)))
                .thenReturn(page);

        assertEquals(0, pipeline.deltaUpdateMovies());
        assertEquals(0, movieRepository.count());
        Optional<TmdbSyncCursor> cursor = cursorRepository.findById(TmdbSyncCursor.SINGLETON_ID);
        assertTrue(cursor.isPresent());
        assertEquals(0, cursor.get().getLastPage());
    }
}
