package com.mopo.controller;

import com.mopo.entity.*;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.SubscriptionPlanRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.UserSubscriptionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * Proves the tier gate end to end at the HTTP layer: a FREE user gets
 * 402 Payment Required on the PRO-only endpoints, while a PRO user passes
 * the gate (200). The gated endpoints are the ones whose plan flag is
 * PRO/ENTERPRISE-only in the seeded plans (Flyway V6):
 * AI valuation (POST /api/v1/valuation/calculate, /grade-deal) and
 * advanced analytics (GET /api/v1/analytics/dashboard).
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class TierGateControllerTest {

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

        User freeUser = new User("Free User", "free@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Free Inc");
        freeUser.setSubscriptionTier("FREE");
        userRepository.save(freeUser);

        SubscriptionPlan proPlan = new SubscriptionPlan();
        proPlan.setTier(SubscriptionTier.PRO);
        proPlan.setName("Pro");
        proPlan.setDescription("For studios managing multiple films");
        proPlan.setMonthlyPriceUsd(new BigDecimal("299.00"));
        proPlan.setAiValuation(true);
        proPlan.setAdvancedAnalytics(true);
        proPlan.setPiracyDetection(true);
        proPlan.setActive(true);
        planRepository.save(proPlan);

        User proUser = new User("Pro User", "pro@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Pro Inc");
        proUser.setSubscriptionTier("PRO");
        userRepository.save(proUser);

        UserSubscription proSub = new UserSubscription();
        proSub.setUser(proUser);
        proSub.setPlan(proPlan);
        proSub.setStatus(SubscriptionStatus.ACTIVE);
        proSub.setStripeSubscriptionId("sub_test_pro");
        proSub.setStripeCustomerId("cus_test_pro");
        subscriptionRepository.save(proSub);
    }

    @Test
    @WithMockUser(username = "free@mopo.com", roles = "B2B_USER")
    void freeUserGets402OnAnalyticsDashboard() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    @WithMockUser(username = "pro@mopo.com", roles = "B2B_USER")
    void proUserGets200OnAnalyticsDashboard() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "free@mopo.com", roles = "B2B_USER")
    void freeUserGets402OnValuationCalculate() throws Exception {
        mockMvc.perform(post("/api/v1/valuation/calculate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\": \"Drama\", \"runtimeMinutes\": 120}"))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    @WithMockUser(username = "pro@mopo.com", roles = "B2B_USER")
    void proUserPassesValuationCalculateGate() throws Exception {
        mockMvc.perform(post("/api/v1/valuation/calculate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\": \"Drama\", \"runtimeMinutes\": 120}"))
                .andExpect(status().isOk());
    }

    @Test
    @WithMockUser(username = "free@mopo.com", roles = "B2B_USER")
    void freeUserGets402OnGradeDeal() throws Exception {
        mockMvc.perform(post("/api/v1/valuation/grade-deal").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"filmMetadataId\": 1, \"platform\": \"Netflix\", \"offerAmount\": 100000, \"termYears\": 5, \"territory\": \"US\"}"))
                .andExpect(status().isPaymentRequired());
    }

    @Test
    void unauthenticatedDashboardGets401() throws Exception {
        mockMvc.perform(get("/api/v1/analytics/dashboard"))
                .andExpect(status().isUnauthorized());
    }
}
