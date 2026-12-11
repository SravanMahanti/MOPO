package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.MovieSpecifications;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Two-tier catalog (V45): display vs context_only vs hidden.
 *
 * Pins the behaviours the tier split exists for:
 *  - rails/browse (no q) never show context_only or hidden;
 *  - search (q) finds context_only, never hidden;
 *  - originalLanguage=te is an exact filter that finds Telugu-original
 *    films the display-language LIKE filter misses;
 *  - titleAliases are searchable;
 *  - hidden detail is 404, context_only detail is served;
 *  - similar/recommendation candidates are display-only.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MovieTwoTierCatalogTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    private Movie movie(String title, String tier, String originalLanguage,
                        String language, LocalDate releaseDate) {
        Movie m = new Movie(title, "test", "", releaseDate);
        m.setVisibilityTier(tier);
        m.setOriginalLanguage(originalLanguage);
        m.setLanguage(language);
        m.setGenre("Drama");
        return m;
    }

    /** Display Telugu film whose spoken-language list lacks "Telugu" —
     *  the exact row shape the old language filter missed. */
    private Movie displayTelugu() {
        return movieRepository.save(movie("Display Telugu Film",
                Movie.TIER_DISPLAY, "te", "English", LocalDate.of(2024, 5, 1)));
    }

    private Movie contextTelugu() {
        Movie m = movie("Ancient Context Classic",
                Movie.TIER_CONTEXT_ONLY, "te", "Telugu", LocalDate.of(1962, 3, 1));
        m.setTitleAliases("Prachina Katha, Old Story");
        m.setCatalogSource("wikidata");
        m.setCatalogLicense("CC0");
        return movieRepository.save(m);
    }

    private Movie hiddenTelugu() {
        return movieRepository.save(movie("Hidden Junk Record",
                Movie.TIER_HIDDEN, "te", "Telugu", LocalDate.of(2025, 1, 1)));
    }

    @Test
    void originalLanguageFilterIsExactAndFindsFilmsDisplayLanguageMisses() {
        displayTelugu();
        movieRepository.save(movie("Hindi Display Film",
                Movie.TIER_DISPLAY, "hi", "Hindi", LocalDate.of(2024, 1, 1)));

        // Exact code match finds the Telugu-original film even though its
        // display language is "English".
        List<Movie> te = movieRepository.findAll(
                MovieSpecifications.withFilters(null, null, null, "te", false));
        assertEquals(1, te.size());
        assertEquals("Display Telugu Film", te.get(0).getTitle());

        // Exact, not prefix: "t" matches nothing.
        assertTrue(movieRepository.findAll(
                MovieSpecifications.withFilters(null, null, null, "t", false)).isEmpty());

        // The old display-language filter still misses it (documented flaw,
        // semantics intentionally unchanged).
        assertTrue(movieRepository.findAll(
                MovieSpecifications.withFilters(null, null, "Telugu")).isEmpty());
    }

    @Test
    void railsExcludeContextAndHiddenSearchIncludesContextOnly() throws Exception {
        displayTelugu();
        contextTelugu();
        hiddenTelugu();

        // Browse/rail: no q -> display only.
        mockMvc.perform(get("/api/v1/movies")
                        .param("originalLanguage", "te").param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("Display Telugu Film"))
                .andExpect(jsonPath("$.data.items[0].visibilityTier").value("display"));

        // includeContext=true browse -> display + context, still no hidden.
        mockMvc.perform(get("/api/v1/movies")
                        .param("originalLanguage", "te")
                        .param("includeContext", "true").param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(2));

        // Search by the context film's title finds it automatically.
        mockMvc.perform(get("/api/v1/movies").param("q", "Ancient Context"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].visibilityTier").value("context_only"))
                .andExpect(jsonPath("$.data.items[0].catalogSource").value("wikidata"));

        // Search never finds hidden, even by exact title.
        mockMvc.perform(get("/api/v1/movies").param("q", "Hidden Junk"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(0));
    }

    @Test
    void searchMatchesTitleAliases() throws Exception {
        contextTelugu();

        mockMvc.perform(get("/api/v1/movies").param("q", "Prachina Katha"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("Ancient Context Classic"));
    }

    @Test
    void newestRailsExcludeContextAndHiddenAndSupportOriginalLanguage() throws Exception {
        displayTelugu();   // 2024
        contextTelugu();   // 1962
        hiddenTelugu();    // 2025 — newest, must not top the rail

        mockMvc.perform(get("/api/v1/movies")
                        .param("sort", "newest")
                        .param("originalLanguage", "te").param("size", "36"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.totalItems").value(1))
                .andExpect(jsonPath("$.data.items[0].title").value("Display Telugu Film"));

        // Repository-level: legacy findNewest is display-only too.
        assertEquals(1, movieRepository.findNewest(null, null, null,
                PageRequest.of(0, 36)).getTotalElements());
    }

    @Test
    void hiddenDetailIs404ContextDetailIsServed() throws Exception {
        Movie context = contextTelugu();
        Movie hidden = hiddenTelugu();

        mockMvc.perform(get("/api/v1/movies/" + hidden.getId()))
                .andExpect(status().isNotFound());

        mockMvc.perform(get("/api/v1/movies/" + context.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.movie.title").value("Ancient Context Classic"))
                .andExpect(jsonPath("$.data.movie.visibilityTier").value("context_only"));
    }

    @Test
    void similarCandidatesAreDisplayOnly() throws Exception {
        Movie source = movieRepository.save(movie("Source Telugu Drama",
                Movie.TIER_DISPLAY, "te", "Telugu", LocalDate.of(2023, 1, 1)));
        movieRepository.save(movie("Display Similar Drama",
                Movie.TIER_DISPLAY, "te", "Telugu", LocalDate.of(2022, 1, 1)));
        movieRepository.save(movie("Context Similar Drama",
                Movie.TIER_CONTEXT_ONLY, "te", "Telugu", LocalDate.of(1960, 1, 1)));
        movieRepository.save(movie("Hidden Similar Drama",
                Movie.TIER_HIDDEN, "te", "Telugu", LocalDate.of(2021, 1, 1)));

        mockMvc.perform(get("/api/v1/recommendations/movies/" + source.getId() + "/similar"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Display Similar Drama"));
    }

    @Test
    void legacyThreeArgSpecIsDisplayOnly() {
        displayTelugu();
        contextTelugu();
        hiddenTelugu();

        List<Movie> all = movieRepository.findAll(
                MovieSpecifications.withFilters(null, null, null));
        assertEquals(1, all.size());
        assertEquals("Display Telugu Film", all.get(0).getTitle());
    }
}
