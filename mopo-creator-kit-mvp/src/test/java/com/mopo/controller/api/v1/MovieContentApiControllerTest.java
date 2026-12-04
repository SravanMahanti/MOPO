package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.entity.MovieContent;
import com.mopo.entity.MovieContentType;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieContentRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.MovieContentService;
import com.mopo.service.TmdbService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P2 "Videos & interviews" at the HTTP layer: public reads stay public
 * (no login, no redirect), B2B create validates Instagram URLs through
 * MovieContentService, and delete is owner-or-admin only. Anonymous calls
 * to the B2B endpoints get 401 JSON, never a 302 to /login.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MovieContentApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private MovieContentRepository movieContentRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieContentService movieContentService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private TmdbService tmdbService;

    private Movie movie;
    private User b2bUser;
    private User otherB2bUser;

    @BeforeEach
    void setUp() {
        movieContentRepository.deleteAll();
        movieRepository.deleteAll();
        userRepository.deleteAll();

        movie = new Movie("RRR", "A fictional story about two revolutionaries",
                "/img/rrr.jpg", LocalDate.of(2022, 3, 25));
        movie.setTmdbId(635);
        movieRepository.save(movie);

        b2bUser = userRepository.save(new User("Studio Admin", "studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        otherB2bUser = userRepository.save(new User("Other Studio", "other@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Inc"));
        userRepository.save(new User("Fan", "fan@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));
    }

    private TmdbService.TmdbVideo video(String key, String name, String type, boolean official) {
        TmdbService.TmdbVideo video = new TmdbService.TmdbVideo();
        video.key = key;
        video.name = name;
        video.type = type;
        video.official = official;
        video.publishedAt = "2026-01-01T00:00:00.000Z";
        video.site = "YouTube";
        return video;
    }

    @Test
    void publicContentReturnsEmptyListWhenMovieHasNoContent() throws Exception {
        mockMvc.perform(get("/api/v1/movies/" + movie.getId() + "/content"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isArray())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void publicContentListsNewestFirst() throws Exception {
        MovieContent older = movieContentService.createContent(movie, MovieContentType.TEASER,
                "Teaser", "https://www.youtube.com/watch?v=AAAAAAAAAAA",
                "DVV Entertainment", null, b2bUser, false);
        older.setCreatedAt(LocalDateTime.now().minusDays(1));
        movieContentRepository.save(older);
        movieContentService.createContent(movie, MovieContentType.TRAILER,
                "Official Trailer", "https://www.youtube.com/watch?v=BBBBBBBBBBB",
                "DVV Entertainment", 178, b2bUser, false);

        mockMvc.perform(get("/api/v1/movies/" + movie.getId() + "/content"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].title").value("Official Trailer"))
                .andExpect(jsonPath("$.data[0].type").value("TRAILER"))
                .andExpect(jsonPath("$.data[0].youtubeKey").value("BBBBBBBBBBB"))
                .andExpect(jsonPath("$.data[1].title").value("Teaser"));
    }

    @Test
    void publicContentByTmdbIdFallsBackToLocalMovie() throws Exception {
        movieContentService.createContent(movie, MovieContentType.INTERVIEW,
                "Cast Interview", "https://www.youtube.com/watch?v=CCCCCCCCCCC",
                "TV9", null, b2bUser, false);

        // 635 is the TMDB id, not the local id — the endpoint still finds the movie.
        mockMvc.perform(get("/api/v1/movies/635/content"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("Cast Interview"));
    }

    @Test
    void publicContentForUnknownMovieIsEmptyListNotError() throws Exception {
        mockMvc.perform(get("/api/v1/movies/999999/content"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void publicVideosReturnsEmptyListWhenTmdbHasNone() throws Exception {
        when(tmdbService.getMovieVideos(anyInt())).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/movies/" + movie.getId() + "/videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    void publicVideosReturnsStubbedYoutubeVideos() throws Exception {
        when(tmdbService.getMovieVideos(635)).thenReturn(List.of(
                video("BBBBBBBBBBB", "Official Trailer", "Trailer", true),
                video("AAAAAAAAAAA", "Teaser", "Teaser", false)));

        mockMvc.perform(get("/api/v1/movies/635/videos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].key").value("BBBBBBBBBBB"))
                .andExpect(jsonPath("$.data[0].official").value(true))
                .andExpect(jsonPath("$.data[0].site").value("YouTube"))
                .andExpect(jsonPath("$.data[1].type").value("Teaser"));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void b2bCreateContentSucceeds() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TRAILER\",\"title\":\"Official Trailer\","
                                + "\"url\":\"https://www.youtube.com/watch?v=BBBBBBBBBBB\","
                                + "\"source\":\"DVV Entertainment\",\"durationSeconds\":178}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.type").value("TRAILER"))
                .andExpect(jsonPath("$.data.platform").value("YOUTUBE"))
                .andExpect(jsonPath("$.data.youtubeKey").value("BBBBBBBBBBB"))
                .andExpect(jsonPath("$.data.movieId").value(movie.getId()));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void b2bCreateRejectsInvalidInstagramUrl() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INSTAGRAM_REEL\",\"title\":\"Reel\","
                                + "\"url\":\"https://www.instagram.com/dvv.entertainment/\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void b2bCreateAcceptsEmbeddableInstagramReel() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"INSTAGRAM_REEL\",\"title\":\"BTS Reel\","
                                + "\"url\":\"https://www.instagram.com/reel/C1234567890/\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.platform").value("INSTAGRAM"))
                .andExpect(jsonPath("$.data.youtubeKey").doesNotExist());
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void b2bCreateRejectsUnknownType() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"CLIP\",\"title\":\"Clip\","
                                + "\"url\":\"https://www.youtube.com/watch?v=BBBBBBBBBBB\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "fan@example.com", roles = "B2C_USER")
    void b2cUserCannotCreateContent() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TRAILER\",\"title\":\"Trailer\","
                                + "\"url\":\"https://www.youtube.com/watch?v=BBBBBBBBBBB\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void anonymousCreateGets401NotRedirect() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/movies/" + movie.getId() + "/content").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"type\":\"TRAILER\",\"title\":\"Trailer\","
                                + "\"url\":\"https://www.youtube.com/watch?v=BBBBBBBBBBB\"}"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void ownerCanDeleteContent() throws Exception {
        MovieContent content = movieContentService.createContent(movie, MovieContentType.TRAILER,
                "Trailer", "https://www.youtube.com/watch?v=BBBBBBBBBBB",
                "DVV Entertainment", null, b2bUser, false);

        mockMvc.perform(delete("/api/v1/b2b/content/" + content.getId()).with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));

        mockMvc.perform(get("/api/v1/movies/" + movie.getId() + "/content"))
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @WithMockUser(username = "other@example.com", roles = "B2B_USER")
    void nonOwnerB2bCannotDeleteContent() throws Exception {
        MovieContent content = movieContentService.createContent(movie, MovieContentType.TRAILER,
                "Trailer", "https://www.youtube.com/watch?v=BBBBBBBBBBB",
                "DVV Entertainment", null, b2bUser, false);

        mockMvc.perform(delete("/api/v1/b2b/content/" + content.getId()).with(csrf()))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousDeleteGets401NotRedirect() throws Exception {
        MovieContent content = movieContentService.createContent(movie, MovieContentType.TRAILER,
                "Trailer", "https://www.youtube.com/watch?v=BBBBBBBBBBB",
                "DVV Entertainment", null, b2bUser, false);

        mockMvc.perform(delete("/api/v1/b2b/content/" + content.getId()).with(csrf()))
                .andExpect(status().isUnauthorized());
    }
}
