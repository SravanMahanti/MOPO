package com.mopo.controller;

import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for POST /api/v1/analytics/movies/{id}/refresh-tmdb (Phase 2,
 * WS3). The refresh lived only in the deleted Thymeleaf analytics
 * controller before; this is the API replacement the Next.js movies page
 * uses. No live TMDB call is made here: the 404/400 paths are exercised
 * without one (a successful refresh needs TMDB, so it is not asserted).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class RefreshTmdbTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private MovieRepository movieRepository;

    @Test
    @WithMockUser(username = "refresh@mopo.com", roles = "B2B_USER")
    void refreshMissingMovieIs404() throws Exception {
        mockMvc.perform(post("/api/v1/analytics/movies/999999/refresh-tmdb").with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "refresh@mopo.com", roles = "B2B_USER")
    void refreshMovieWithoutTmdbIdIs400() throws Exception {
        Movie movie = new Movie();
        movie.setTitle("Local Only Film");
        movie.setGenre("Drama");
        movieRepository.save(movie);

        mockMvc.perform(post("/api/v1/analytics/movies/" + movie.getId() + "/refresh-tmdb").with(csrf()))
                .andExpect(status().isBadRequest());
    }
}
