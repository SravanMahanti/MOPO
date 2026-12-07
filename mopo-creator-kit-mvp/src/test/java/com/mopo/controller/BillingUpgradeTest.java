package com.mopo.controller;

import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.UserRepository;
import com.mopo.service.StripeService;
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

import java.math.BigDecimal;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Tests for POST /api/v1/billing/upgrade (Phase 2, WS3). The Next.js
 * billing page already called this endpoint, but it did not exist — the
 * only subscribe path was the Thymeleaf form POST, which is deleted with
 * the migration. Stripe itself is mocked: no live Stripe call is made.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class BillingUpgradeTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private StripeService stripeService;

    @BeforeEach
    void setUp() throws Exception {
        userRepository.deleteAll();
        User user = new User("Billing User", "billing@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Billing Inc");
        user.setSubscriptionTier("FREE");
        userRepository.save(user);

        SubscriptionPlan starter = new SubscriptionPlan();
        starter.setTier(SubscriptionTier.STARTER);
        starter.setName("Starter");
        starter.setMonthlyPriceUsd(new BigDecimal("99.00"));
        starter.setStripePriceId("price_test_starter");
        starter.setActive(true);
        when(stripeService.getAvailablePlans()).thenReturn(List.of(starter));
        when(stripeService.createCheckoutSession(any(), any()))
                .thenReturn("https://checkout.stripe.test/session-123");
    }

    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void upgradeStarterReturnsCheckoutUrl() throws Exception {
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"starter\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.checkoutUrl").value("https://checkout.stripe.test/session-123"))
                .andExpect(jsonPath("$.data.planId").value("STARTER"));
    }

    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void upgradeFreePlanIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"free\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void upgradeUnknownPlanIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"platinum\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void upgradeWhenStripeDisabledIsRejected() throws Exception {
        when(stripeService.createCheckoutSession(any(), any()))
                .thenThrow(new IllegalStateException("Stripe is not enabled"));
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"starter\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void upgradeRequiresAuth() throws Exception {
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"starter\"}"))
                .andExpect(status().isUnauthorized());
    }

    /**
     * BU-8: the subscription response must tell the page whether a plan can
     * actually be bought, so the page never shows a dead "Upgrade Now"
     * button. In tests Stripe is disabled (stripe.enabled defaults false),
     * so the mocked Starter plan (which has a price id) reports
     * available=false with the billing-not-configured reason.
     */
    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void subscriptionReportsPlanUnavailableWhenStripeDisabled() throws Exception {
        mockMvc.perform(get("/api/v1/billing/subscription"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.plans[0].tier").value("STARTER"))
                .andExpect(jsonPath("$.data.plans[0].available").value(false))
                // Round 4: the reason names the actual blocker (Stripe not
                // set up) instead of the generic "not yet configured" text,
                // so the billing page can say plainly why paid upgrades
                // are off.
                .andExpect(jsonPath("$.data.plans[0].unavailableReason")
                        .value("Paid plans are not available yet — Stripe payments are not set up"));
    }

    @Test
    @WithMockUser(username = "billing@mopo.com", roles = "B2B_USER")
    void upgradePlanWithoutPriceIdIsRejected() throws Exception {
        SubscriptionPlan noPrice = new SubscriptionPlan();
        noPrice.setTier(SubscriptionTier.STARTER);
        noPrice.setName("Starter");
        noPrice.setMonthlyPriceUsd(new BigDecimal("99.00"));
        noPrice.setStripePriceId(null);
        noPrice.setActive(true);
        when(stripeService.getAvailablePlans()).thenReturn(List.of(noPrice));
        mockMvc.perform(post("/api/v1/billing/upgrade").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"planId\":\"starter\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This plan is not yet available for purchase"));
    }
}
