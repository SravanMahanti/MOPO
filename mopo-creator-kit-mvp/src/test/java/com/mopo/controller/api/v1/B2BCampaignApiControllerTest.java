package com.mopo.controller.api.v1;

import com.mopo.entity.User;
import com.mopo.entity.UserRole;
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
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * BR-8: creating a campaign with an invalid campaignType (or
 * winnerSelectionMethod) returned 500 ("No enum constant ...") instead of
 * 400 with a validation message.
 *
 * Fix (audit round, pushed in fix round 1): CampaignType.valueOf and
 * WinnerSelectionMethod.valueOf are wrapped in try/catch returning 400
 * with the invalid value and the list of valid values. These tests pin
 * that contract — the fix was never verified live and had no test.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:testdb-campaign-enum;DB_CLOSE_DELAY=-1;DB_CLOSE_ON_EXIT=FALSE"
})
@Transactional
class B2BCampaignApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
        userRepository.save(new User("Studio Admin", "studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void invalidCampaignTypeReturns400Not500() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Bad Enum Campaign", "campaignType": "GIVEAWAY",
                                 "prizeDescription": "test prize"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Invalid campaignType: GIVEAWAY")))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("MEET_AND_GREET")));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void invalidWinnerSelectionMethodReturns400Not500() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Bad Winner Method", "campaignType": "MEET_AND_GREET",
                                 "winnerSelectionMethod": "NOT_A_METHOD",
                                 "prizeDescription": "test prize"}"""))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false))
                .andExpect(jsonPath("$.error").value(org.hamcrest.Matchers.containsString("Invalid winnerSelectionMethod: NOT_A_METHOD")));
    }

    @Test
    @WithMockUser(username = "studio@example.com", roles = "B2B_USER")
    void validCampaignTypeStillCreatesCampaign() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"title": "Good Campaign", "campaignType": "MEET_AND_GREET",
                                 "prizeDescription": "test prize"}"""))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.title").value("Good Campaign"));
    }
}
