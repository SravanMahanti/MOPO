package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * R3-1: sort=newest must put NULL releaseDates LAST.
 * Regression test for the live bug: the round-2 fix used
 * Sort.Order.desc("releaseDate").with(Sort.NullHandling.NULLS_LAST), but
 * Spring Data JPA 3.2 drops NullHandling for Criteria queries
 * (JpaSpecificationExecutor path), so Postgres (NULLS FIRST on DESC by
 * default) returned dateless movies first.
 *
 * H2 defaults to NULLS LOW (nulls last on DESC), which would mask the bug,
 * so this test class runs against its own in-memory DB with
 * DEFAULT_NULL_ORDERING=HIGH to mimic Postgres semantics.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb-sort;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE;DEFAULT_NULL_ORDERING=HIGH"
})
@Transactional
class MovieNewestSortTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    private Movie telugu(String title, LocalDate releaseDate) {
        Movie m = new Movie(title, "test", "", releaseDate);
        m.setLanguage("Telugu");
        return m;
    }

    @Test
    void newestSortPutsNullDatedMoviesLast() throws Exception {
        movieRepository.save(telugu("Dated Older", LocalDate.of(2026, 10, 30)));
        movieRepository.save(telugu("Dateless A", null));
        movieRepository.save(telugu("Dated Newest", LocalDate.of(2026, 12, 4)));
        movieRepository.save(telugu("Dateless B", null));

        mockMvc.perform(get("/api/v1/movies")
                        .param("language", "Telugu")
                        .param("sort", "newest")
                        .param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(4))
                .andExpect(jsonPath("$.data.items[0].title").value("Dated Newest"))
                .andExpect(jsonPath("$.data.items[1].title").value("Dated Older"))
                .andExpect(jsonPath("$.data.items[2].title").value("Dateless B"))
                .andExpect(jsonPath("$.data.items[3].title").value("Dateless A"));
    }

    /**
     * Round 4: the exact live call shape that 400'd on production Postgres
     * (no q, no genre — both null) must return 200. H2 cannot reproduce the
     * "function lower(bytea) does not exist" failure (it tolerates the null
     * parameter), so this test pins the behaviour the fix guarantees; the
     * Postgres proof is the psql check (a bytea parameter inside
     * lower(('%'||?||'%')) fails, a text parameter works) plus the live
     * production error. The fix removes the bug class entirely: the
     * Criteria-API implementation never binds a null parameter.
     */
    @Test
    void newestSortWithNoFiltersAtAllReturns200() throws Exception {
        movieRepository.save(telugu("Dated Older", LocalDate.of(2026, 10, 30)));
        movieRepository.save(telugu("Dateless A", null));
        movieRepository.save(telugu("Dated Newest", LocalDate.of(2026, 12, 4)));

        mockMvc.perform(get("/api/v1/movies")
                        .param("sort", "newest")
                        .param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[0].title").value("Dated Newest"))
                .andExpect(jsonPath("$.data.items[1].title").value("Dated Older"))
                .andExpect(jsonPath("$.data.items[2].title").value("Dateless A"));
    }

    @Test
    void newestSortWithSearchTermFiltersAndOrders() throws Exception {
        movieRepository.save(telugu("Dated Older", LocalDate.of(2026, 10, 30)));
        movieRepository.save(telugu("Dated Newest", LocalDate.of(2026, 12, 4)));
        movieRepository.save(telugu("Other Film", LocalDate.of(2026, 11, 15)));

        mockMvc.perform(get("/api/v1/movies")
                        .param("language", "Telugu")
                        .param("q", "Dated")
                        .param("sort", "newest")
                        .param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2))
                .andExpect(jsonPath("$.data.items[0].title").value("Dated Newest"))
                .andExpect(jsonPath("$.data.items[1].title").value("Dated Older"));
    }

    @Test
    void newestSortSecondPageHasNoOverlap() throws Exception {
        movieRepository.save(telugu("Film A", LocalDate.of(2026, 12, 4)));
        movieRepository.save(telugu("Film B", LocalDate.of(2026, 12, 3)));
        movieRepository.save(telugu("Film C", LocalDate.of(2026, 12, 2)));

        mockMvc.perform(get("/api/v1/movies")
                        .param("language", "Telugu")
                        .param("sort", "newest")
                        .param("page", "1")
                        .param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(3))
                .andExpect(jsonPath("$.data.items[0].title").value("Film C"));
    }
}
