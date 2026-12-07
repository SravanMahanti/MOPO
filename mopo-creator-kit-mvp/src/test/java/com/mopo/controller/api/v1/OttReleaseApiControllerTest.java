package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.entity.OttRelease;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.OttReleaseRepository;
import com.mopo.service.OttReleaseService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.ZoneId;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * OTT Releases endpoint: anonymous read (no login bounce), week buckets,
 * platform grouping, and catalog enrichment (poster + movie link when the
 * title matches a movie; title-only otherwise). Dates are relative to
 * the current Asia/Kolkata week so the test is date-independent.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class OttReleaseApiControllerTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private OttReleaseRepository ottReleaseRepository;
    @Autowired
    private MovieRepository movieRepository;
    @Autowired
    private OttReleaseService ottReleaseService;

    private LocalDate monday;
    private Long srimathiMovieId;

    @BeforeEach
    void setUp() {
        ottReleaseRepository.deleteAll();
        movieRepository.deleteAll();
        ottReleaseService.clearCache();

        monday = OttReleaseService.weekWindow(LocalDate.now(ZoneId.of("Asia/Kolkata"))).start();

        // Catalog match for Srimathi (enrichment must attach movieId + poster).
        Movie srimathi = movieRepository.save(
                new Movie("Srimathi", "Telugu drama", "/img/srimathi.jpg", monday.minusDays(30)));
        srimathiMovieId = srimathi.getId();

        ottReleaseRepository.save(new OttRelease("Srimathi", "ZEE5", monday.plusDays(4),
                OttRelease.Origin.ORIGINAL, OttRelease.Source.MANUAL));
        // No catalog row for this one — must still render, title-only.
        ottReleaseRepository.save(new OttRelease("Test Week Film", "Netflix", monday.plusDays(3),
                OttRelease.Origin.ORIGINAL, OttRelease.Source.MANUAL));
        ottReleaseRepository.save(new OttRelease("Test Still New", "Sun NXT", monday.minusDays(10),
                OttRelease.Origin.ORIGINAL, OttRelease.Source.MANUAL));
        ottReleaseRepository.save(new OttRelease("Test Coming Soon", "aha", monday.plusDays(10),
                OttRelease.Origin.DUBBED, OttRelease.Source.MANUAL));
    }

    @Test
    void anonymousGetReturnsWeeklyBuckets() throws Exception {
        mockMvc.perform(get("/api/v1/ott-releases"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.weekStart").value(monday.toString()))
                .andExpect(jsonPath("$.data.weekEnd").value(monday.plusDays(6).toString()))
                .andExpect(jsonPath("$.data.totalThisWeek").value(2))
                // TMDB key is blank in the test profile -> live merge off.
                .andExpect(jsonPath("$.data.tmdbLive").value(false))
                .andExpect(jsonPath("$.data.thisWeek.length()").value(2))
                .andExpect(jsonPath("$.data.stillNew.length()").value(1))
                .andExpect(jsonPath("$.data.stillNew[0].titles[0].title").value("Test Still New"))
                .andExpect(jsonPath("$.data.comingSoon.length()").value(1))
                .andExpect(jsonPath("$.data.comingSoon[0].titles[0].title").value("Test Coming Soon"))
                .andExpect(jsonPath("$.data.comingSoon[0].titles[0].origin").value("DUBBED"));
    }

    @Test
    void catalogMatchEnrichesAndUnmatchedTitleStillRenders() throws Exception {
        mockMvc.perform(get("/api/v1/ott-releases"))
                .andExpect(status().isOk())
                // ZEE5 group: Srimathi enriched with the movie link + poster.
                .andExpect(jsonPath("$.data.thisWeek[?(@.platform == 'ZEE5')].titles[0].title")
                        .value("Srimathi"))
                .andExpect(jsonPath("$.data.thisWeek[?(@.platform == 'ZEE5')].titles[0].movieId")
                        .value(srimathiMovieId.intValue()))
                .andExpect(jsonPath("$.data.thisWeek[?(@.platform == 'ZEE5')].titles[0].posterUrl")
                        .value("/img/srimathi.jpg"))
                // Netflix group: title renders with no movieId (no catalog match).
                .andExpect(jsonPath("$.data.thisWeek[?(@.platform == 'Netflix')].titles[0].title")
                        .value("Test Week Film"))
                .andExpect(jsonPath("$.data.thisWeek[?(@.platform == 'Netflix')].titles[0].movieId")
                        .doesNotExist());
    }
}
