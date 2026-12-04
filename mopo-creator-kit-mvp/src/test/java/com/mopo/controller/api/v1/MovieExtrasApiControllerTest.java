package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * IMDb small additions at the HTTP layer: trivia/quotes (submit →
 * unapproved → admin approve → public), box office strip (producer row
 * wins, TMDB budget/revenue fallback, 404 when neither), star ratings
 * (one per user, average + count), spoiler flags, helpful votes, and
 * person pages. Public GETs stay public for anonymous visitors.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class MovieExtrasApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Movie rrr;
    private Movie kalki;

    @BeforeEach
    void setUp() {
        movieRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("Admin", "imdb-admin@example.com",
                passwordEncoder.encode("password"), UserRole.ADMIN, null));
        userRepository.save(new User("Studio", "imdb-studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        userRepository.save(new User("Fan One", "imdb-fan1@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));
        userRepository.save(new User("Fan Two", "imdb-fan2@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));

        rrr = movieRepository.save(new Movie("RRR", "A fictional story about two revolutionaries",
                "/img/rrr.jpg", LocalDate.of(2022, 3, 25)));
        rrr.setTmdbId(635);
        rrr.setCast("N. T. Rama Rao Jr., Ram Charan, Prabhas");
        movieRepository.save(rrr);

        kalki = movieRepository.save(new Movie("Kalki 2898-AD", "A dystopian epic",
                "/img/kalki.jpg", LocalDate.of(2024, 6, 27)));
        kalki.setTmdbId(635001);
        kalki.setCast("Prabhas, Amitabh Bachchan, Kamal Haasan");
        kalki.setBudget(new BigDecimal("75000000"));
        kalki.setRevenue(new BigDecimal("141000000"));
        movieRepository.save(kalki);
    }

    private long postAndGetId(String url, String body, String username, String role) throws Exception {
        MvcResult result = mockMvc.perform(post(url).with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user(username).roles(role))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        String json = result.getResponse().getContentAsString();
        int idStart = json.indexOf("\"id\":") + 5;
        int idEnd = json.indexOf(",", idStart);
        return Long.parseLong(json.substring(idStart, idEnd).trim());
    }

    @Test
    @WithMockUser(username = "imdb-fan1@example.com", roles = "B2C_USER")
    void triviaNeedsAdminApprovalBeforeItShows() throws Exception {
        long id = postAndGetId("/api/v1/movies/" + rrr.getId() + "/trivia",
                "{\"fact\":\"The Naatu Naatu sequence was shot in Ukraine.\"}",
                "imdb-fan1@example.com", "B2C_USER");

        // Unapproved: invisible on the public list.
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/trivia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());

        // Non-admin cannot approve.
        mockMvc.perform(post("/api/v1/admin/trivia/" + id + "/approve").with(csrf()))
                .andExpect(status().isForbidden());

        // Admin approves; now it shows.
        mockMvc.perform(post("/api/v1/admin/trivia/" + id + "/approve").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-admin@example.com")
                                .roles("ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.approved").value(true));

        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/trivia"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].fact").value("The Naatu Naatu sequence was shot in Ukraine."))
                .andExpect(jsonPath("$.data[0].submittedByName").value("Fan One"));
    }

    @Test
    @WithMockUser(username = "imdb-fan1@example.com", roles = "B2C_USER")
    void blankTriviaIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/trivia").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"fact\":\"  \"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "imdb-fan1@example.com", roles = "B2C_USER")
    void quotesFlowWithCharacter() throws Exception {
        long id = postAndGetId("/api/v1/movies/" + rrr.getId() + "/quotes",
                "{\"quote\":\"I will not bow down.\",\"character\":\"Komaram Bheem\"}",
                "imdb-fan1@example.com", "B2C_USER");

        mockMvc.perform(post("/api/v1/admin/quotes/" + id + "/approve").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-admin@example.com")
                                .roles("ADMIN")))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/quotes"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].quote").value("I will not bow down."))
                .andExpect(jsonPath("$.data[0].character").value("Komaram Bheem"));
    }

    @Test
    void boxOfficeFallsBackToTmdbThen404() throws Exception {
        // Kalki has TMDB budget/revenue: shown with source TMDB.
        mockMvc.perform(get("/api/v1/movies/" + kalki.getId() + "/box-office"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("TMDB"))
                .andExpect(jsonPath("$.data.budget").value(75000000))
                .andExpect(jsonPath("$.data.worldwideGross").value(141000000));

        // RRR has neither a producer row nor TMDB figures: 404.
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/box-office"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "imdb-studio@example.com", roles = "B2B_USER")
    void studioSetsBoxOfficeAsProducerSource() throws Exception {
        mockMvc.perform(put("/api/v1/b2b/movies/" + rrr.getId() + "/box-office").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"worldwideGross\":1200000000,\"awardsLine\":\"Won 1 Oscar. Another 5 wins.\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("PRODUCER"))
                .andExpect(jsonPath("$.data.worldwideGross").value(1200000000))
                .andExpect(jsonPath("$.data.awardsLine").value("Won 1 Oscar. Another 5 wins."));

        // Producer row now wins over the (absent) TMDB fallback.
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/box-office"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.source").value("PRODUCER"));
    }

    @Test
    @WithMockUser(username = "imdb-studio@example.com", roles = "B2B_USER")
    void emptyBoxOfficePutIsRejected() throws Exception {
        mockMvc.perform(put("/api/v1/b2b/movies/" + rrr.getId() + "/box-office").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void starRatingsAverageOnePerUser() throws Exception {
        // Fan 1 rates 8.
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/rating").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan1@example.com")
                                .roles("B2C_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":8}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.myRating").value(8))
                .andExpect(jsonPath("$.data.average").value(8.0))
                .andExpect(jsonPath("$.data.voteCount").value(1));

        // Fan 2 rates 10 → average 9, count 2.
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/rating").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan2@example.com")
                                .roles("B2C_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":10}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.average").value(9.0))
                .andExpect(jsonPath("$.data.voteCount").value(2));

        // Fan 1 changes to 6 → average 8, count still 2 (one per user).
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/rating").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan1@example.com")
                                .roles("B2C_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":6}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.average").value(8.0))
                .andExpect(jsonPath("$.data.voteCount").value(2));

        // Anonymous read: average + count, no myRating.
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/rating"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.average").value(8.0))
                .andExpect(jsonPath("$.data.voteCount").value(2))
                .andExpect(jsonPath("$.data.myRating").doesNotExist());
    }

    @Test
    @WithMockUser(username = "imdb-fan1@example.com", roles = "B2C_USER")
    void starsOutOfRangeAreRejected() throws Exception {
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/rating").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"stars\":11}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reviewSpoilerAndHelpfulVotes() throws Exception {
        // Fan 1 writes a spoiler review.
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/review").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan1@example.com")
                                .roles("B2C_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"rating\":9,\"reviewText\":\"The climax twist is wild.\",\"spoiler\":true}"))
                .andExpect(status().isOk());

        MvcResult detail = mockMvc.perform(get("/api/v1/movies/" + rrr.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.reviews.length()").value(1))
                .andExpect(jsonPath("$.data.reviews[0].spoiler").value(true))
                .andExpect(jsonPath("$.data.reviews[0].helpfulCount").value(0))
                .andExpect(jsonPath("$.data.ratingCount").value(1))
                .andReturn();
        String json = detail.getResponse().getContentAsString();
        String marker = "\"reviews\":[{\"id\":";
        int idStart = json.indexOf(marker) + marker.length();
        int idEnd = json.indexOf(",", idStart);
        long reviewId = Long.parseLong(json.substring(idStart, idEnd).trim());

        // Fan 2 marks it helpful; repeat is rejected.
        mockMvc.perform(post("/api/v1/reviews/" + reviewId + "/helpful").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan2@example.com")
                                .roles("B2C_USER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.helpfulCount").value(1));
        mockMvc.perform(post("/api/v1/reviews/" + reviewId + "/helpful").with(csrf())
                        .with(org.springframework.security.test.web.servlet.request
                                .SecurityMockMvcRequestPostProcessors.user("imdb-fan2@example.com")
                                .roles("B2C_USER")))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/movies/" + rrr.getId()))
                .andExpect(jsonPath("$.data.reviews[0].helpfulCount").value(1));
    }

    @Test
    @WithMockUser(username = "imdb-fan1@example.com", roles = "B2C_USER")
    void commentSpoilerFlag() throws Exception {
        mockMvc.perform(post("/api/v1/movies/" + rrr.getId() + "/comment").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"commentText\":\"That interval scene!\",\"spoiler\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.spoiler").value(true));
    }

    @Test
    void personPagesFindFilmography() throws Exception {
        mockMvc.perform(get("/api/v1/people?name=Prabhas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].title").value("Kalki 2898-AD"));

        mockMvc.perform(get("/api/v1/people?name=ram charan"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].title").value("RRR"));

        mockMvc.perform(get("/api/v1/people?name=x"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/v1/people"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void publicExtrasAreAnonymousOk() throws Exception {
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/trivia"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/quotes"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/movies/" + rrr.getId() + "/rating"))
                .andExpect(status().isOk());
        mockMvc.perform(get("/api/v1/people?name=Prabhas"))
                .andExpect(status().isOk());
    }
}
