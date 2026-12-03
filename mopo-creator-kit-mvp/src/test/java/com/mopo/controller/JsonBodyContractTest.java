package com.mopo.controller;

import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.SubscriptionStatus;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.entity.UserSubscription;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.SubscriptionPlanRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.UserSubscriptionRepository;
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
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Regression test for the Phase 2, WS3 JSON-body contract: the Next.js
 * frontend sends JSON bodies on every B2B mutation, but the backend used
 * to bind those endpoints with @RequestParam — Spring does not bind JSON
 * to @RequestParam, so every one of these calls returned 400 before the
 * migration. Each test below is one call the frontend actually makes.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class JsonBodyContractTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private SubscriptionPlanRepository planRepository;
    @Autowired
    private UserSubscriptionRepository subscriptionRepository;
    @Autowired
    private PromotionRepository promotionRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @BeforeEach
    void setUp() {
        subscriptionRepository.deleteAll();
        promotionRepository.deleteAll();
        userRepository.deleteAll();
        planRepository.deleteAll();
        SubscriptionPlan proPlan = new SubscriptionPlan();
        proPlan.setTier(SubscriptionTier.PRO);
        proPlan.setName("Pro");
        proPlan.setMonthlyPriceUsd(new BigDecimal("299.00"));
        proPlan.setAiValuation(true);
        proPlan.setAdvancedAnalytics(true);
        proPlan.setPiracyDetection(true);
        proPlan.setActive(true);
        planRepository.save(proPlan);
        User proUser = new User("Pro User", "probe-pro@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Pro Inc");
        proUser.setSubscriptionTier("PRO");
        userRepository.save(proUser);
        UserSubscription proSub = new UserSubscription();
        proSub.setUser(proUser);
        proSub.setPlan(proPlan);
        proSub.setStatus(SubscriptionStatus.ACTIVE);
        proSub.setStripeSubscriptionId("sub_probe");
        proSub.setStripeCustomerId("cus_probe");
        subscriptionRepository.save(proSub);
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void jsonBodyValuationCalculate() throws Exception {
        mockMvc.perform(post("/api/v1/valuation/calculate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\":\"Drama\",\"runtimeMinutes\":120}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.results").isArray());
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void jsonBodySupercutAnalyze() throws Exception {
        mockMvc.perform(post("/api/v1/supercuts/analyze").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\":\"https://example.com/video.mp4\"}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void jsonBodyPromotionCreate() throws Exception {
        mockMvc.perform(post("/api/v1/promotions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Premiere Night\",\"description\":\"Win tickets\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Premiere Night"));
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void jsonBodyReleaseTimingAnalyze() throws Exception {
        mockMvc.perform(post("/api/v1/release-timing/analyze").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"movieTitle\":\"Test Film\",\"genre\":\"Drama\",\"region\":\"North America\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.recommendedDates").isArray());
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void jsonBodyCampaignCreate() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"Premiere Giveaway\",\"campaignType\":\"PREMIERE_TICKETS\",\"prizeDescription\":\"2 tickets\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("Premiere Giveaway"));
    }

    @Test
    @WithMockUser(username = "probe-pro@mopo.com", roles = "B2B_USER")
    void campaignCreateWithoutTitleIs400() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"campaignType\":\"PREMIERE_TICKETS\"}"))
                .andExpect(status().isBadRequest());
    }
}
