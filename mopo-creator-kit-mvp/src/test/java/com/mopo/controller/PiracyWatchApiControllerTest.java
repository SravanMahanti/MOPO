package com.mopo.controller;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.LeakFindingRepository;
import com.mopo.repository.MonitoredSourceRepository;
import com.mopo.repository.PiracyAlertRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.WatchedFilmRepository;
import com.mopo.service.SerpApiService;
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * PiracyWatch v1 at the HTTP layer (Phase 2): register/list films, manual
 * re-check (rate-limited), manual findings, review status, Telegram source
 * validation, and unauthenticated access. SerpAPI is mocked to return no
 * results, so no live search happens.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PiracyWatchApiControllerTest {

    private static final String FILM_JSON = """
            {"title":"Controller Film","alternateTitles":["Controller Film Telugu"],
             "language":"Telugu","releaseDate":"2026-12-25","runtimeMinutes":150,
             "tmdbId":999,"imdbId":"tt9999999"}
            """;

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private WatchedFilmRepository filmRepository;

    @Autowired
    private MonitoredSourceRepository sourceRepository;

    @Autowired
    private LeakFindingRepository findingRepository;

    @Autowired
    private PiracyAlertRepository alertRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private SerpApiService serpApiService;

    @BeforeEach
    void setUp() {
        alertRepository.deleteAll();
        findingRepository.deleteAll();
        sourceRepository.deleteAll();
        filmRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("Watch User", "watch-user@mopo.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Watch Inc"));
        when(serpApiService.searchForPiracy(anyString(), isNull(), any(String[].class)))
                .thenReturn(List.of());
    }

    private Long registerFilm() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/piracy-watch/films").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FILM_JSON))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Controller Film"))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        long id = Long.parseLong(body.split("\"id\":")[1].split("[,}]")[0].trim());
        assertTrue(id > 0);
        return id;
    }

    @Test
    @WithMockUser(username = "watch-user@mopo.com", roles = "B2B_USER")
    void registerAndListFilms() throws Exception {
        Long filmId = registerFilm();

        mockMvc.perform(get("/api/v1/piracy-watch/films"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(filmId));

        // Duplicate title for the same owner is a 400.
        mockMvc.perform(post("/api/v1/piracy-watch/films").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FILM_JSON))
                .andExpect(status().isBadRequest());

        // Blank title is a 400.
        mockMvc.perform(post("/api/v1/piracy-watch/films").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "watch-user@mopo.com", roles = "B2B_USER")
    void recheckSucceedsThenRateLimits() throws Exception {
        Long filmId = registerFilm();

        mockMvc.perform(post("/api/v1/piracy-watch/films/" + filmId + "/recheck").with(csrf()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.findingsCreated").value(0))
                .andExpect(jsonPath("$.data.serpApiConfigured").value(false))
                .andExpect(jsonPath("$.data.warning").exists());

        mockMvc.perform(post("/api/v1/piracy-watch/films/" + filmId + "/recheck").with(csrf()))
                .andExpect(status().isTooManyRequests());
    }

    @Test
    @WithMockUser(username = "watch-user@mopo.com", roles = "B2B_USER")
    void manualFindingAndReviewFlow() throws Exception {
        Long filmId = registerFilm();

        MvcResult result = mockMvc.perform(post("/api/v1/piracy-watch/films/" + filmId + "/manual-finding")
                        .with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"sourceUrl":"https://t.me/somechannel/9","title":"Controller Film leaked",
                                 "snippet":"forwarded link","confidence":0.9}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("MANUAL_ENTRY"))
                .andExpect(jsonPath("$.data.status").value("NEW"))
                .andReturn();
        String body = result.getResponse().getContentAsString();
        long findingId = Long.parseLong(body.split("\"id\":")[1].split("[,}]")[0].trim());

        mockMvc.perform(get("/api/v1/piracy-watch/films/" + filmId + "/findings"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        // High-confidence manual finding raised exactly one alert.
        mockMvc.perform(get("/api/v1/piracy-watch/alerts"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1));

        mockMvc.perform(post("/api/v1/piracy-watch/findings/" + findingId + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"CONFIRMED\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.status").value("CONFIRMED"));

        // Unknown status value is a 400.
        mockMvc.perform(post("/api/v1/piracy-watch/findings/" + findingId + "/status").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"BOGUS\"}"))
                .andExpect(status().isBadRequest());

        // Unknown film is a 404.
        mockMvc.perform(get("/api/v1/piracy-watch/films/999999/findings"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "watch-user@mopo.com", roles = "B2B_USER")
    void telegramSourceValidation() throws Exception {
        Long filmId = registerFilm();

        mockMvc.perform(post("/api/v1/piracy-watch/films/" + filmId + "/sources").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"TELEGRAM_CHANNEL\",\"identifier\":\"https://example.com/x\"}"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(post("/api/v1/piracy-watch/films/" + filmId + "/sources").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"sourceType\":\"TELEGRAM_CHANNEL\",\"identifier\":\"https://t.me/controllerfilmleaks\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.sourceType").value("TELEGRAM_CHANNEL"));

        mockMvc.perform(get("/api/v1/piracy-watch/films/" + filmId + "/sources"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2));
    }

    @Test
    void unauthenticatedRequestsAreRejected() throws Exception {
        mockMvc.perform(get("/api/v1/piracy-watch/films"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/piracy-watch/films").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(FILM_JSON))
                .andExpect(status().isUnauthorized());
    }
}
