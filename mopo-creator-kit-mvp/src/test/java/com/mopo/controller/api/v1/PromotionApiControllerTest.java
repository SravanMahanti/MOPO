package com.mopo.controller.api.v1;

import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P3 promotion import at the HTTP layer: a promotion links to its movie
 * and carries a type + publish flag; only published promotions appear on
 * the public feed (optionally filtered by movie or type); drafts stay
 * invisible until the owner publishes them.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class PromotionApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private PromotionRepository promotionRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private Movie rrr;
    private Movie pushpa;

    @BeforeEach
    void setUp() {
        promotionRepository.deleteAll();
        movieRepository.deleteAll();
        userRepository.deleteAll();

        userRepository.save(new User("Studio Admin", "promo-studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        userRepository.save(new User("Other Studio", "promo-other@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Inc"));

        rrr = movieRepository.save(new Movie("RRR", "A fictional story about two revolutionaries",
                "/img/rrr.jpg", LocalDate.of(2022, 3, 25)));
        rrr.setTmdbId(635);
        movieRepository.save(rrr);
        pushpa = movieRepository.save(new Movie("Pushpa 2", "Pushpa returns",
                "/img/pushpa2.jpg", LocalDate.of(2024, 12, 5)));
    }

    private String createJson(long movieId, String type, boolean published) {
        return "{\"title\":\"RRR trailer drop\",\"description\":\"Official trailer is out\","
                + "\"movieId\":" + movieId + ",\"type\":\"" + type + "\",\"published\":" + published + "}";
    }

    private long createPromotion(String body) throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/promotions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andReturn();
        String json = result.getResponse().getContentAsString();
        // {"success":true,"data":{"id":1,...}} — pull the id out simply.
        int idStart = json.indexOf("\"id\":") + 5;
        int idEnd = json.indexOf(",", idStart);
        return Long.parseLong(json.substring(idStart, idEnd).trim());
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void createPublishedPromotionLinksMovieAndAppearsInFeed() throws Exception {
        long id = createPromotion(createJson(rrr.getId(), "TRAILER", true));

        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].id").value(id))
                .andExpect(jsonPath("$.data[0].movieId").value(rrr.getId().intValue()))
                .andExpect(jsonPath("$.data[0].movieTitle").value("RRR"))
                .andExpect(jsonPath("$.data[0].type").value("TRAILER"))
                .andExpect(jsonPath("$.data[0].published").value(true));
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void draftPromotionIsHiddenFromPublicFeed() throws Exception {
        createPromotion(createJson(rrr.getId(), "TEASER", false));

        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data").isEmpty());
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void publicFeedFiltersByMovie() throws Exception {
        createPromotion(createJson(rrr.getId(), "TRAILER", true));
        mockMvc.perform(post("/api/v1/promotions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Pushpa 2 teaser\",\"description\":\"Teaser out\","
                                + "\"movieId\":" + pushpa.getId() + ",\"type\":\"TEASER\",\"published\":true}"))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/v1/promotions/public?movieId=" + rrr.getId()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].movieTitle").value("RRR"));

        mockMvc.perform(get("/api/v1/promotions/public?type=TEASER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].movieTitle").value("Pushpa 2"));
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void publishViaUpdateMakesDraftVisible() throws Exception {
        long id = createPromotion(createJson(rrr.getId(), "ANNOUNCEMENT", false));

        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(jsonPath("$.data").isEmpty());

        mockMvc.perform(put("/api/v1/promotions/" + id).with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"RRR trailer drop\",\"description\":\"Official trailer is out\","
                                + "\"movieId\":" + rrr.getId() + ",\"type\":\"ANNOUNCEMENT\",\"published\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.published").value(true));

        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(jsonPath("$.data.length()").value(1));
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void createWithUnknownMovieIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/promotions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(999999L, "TRAILER", true)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void createWithBadTypeIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/promotions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(rrr.getId(), "NOPE", true)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @WithMockUser(username = "promo-studio@example.com", roles = "B2B_USER")
    void nonOwnerCannotUpdate() throws Exception {
        long id = createPromotion(createJson(rrr.getId(), "TRAILER", true));

        // Same request, but as a different studio user — not the owner.
        mockMvc.perform(put("/api/v1/promotions/" + id).with(csrf())
                        .with(SecurityMockMvcRequestPostProcessors.user("promo-other@example.com")
                                .roles("B2B_USER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(createJson(rrr.getId(), "TRAILER", true)))
                .andExpect(status().isNotFound());
    }

    @Test
    void anonymousPublicFeedIsOk() throws Exception {
        mockMvc.perform(get("/api/v1/promotions/public"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true));
    }
}
