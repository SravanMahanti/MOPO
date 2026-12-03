package com.mopo.controller;

import com.mopo.entity.AiFeature;
import com.mopo.entity.AiUsageRecord;
import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.SubscriptionStatus;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.entity.UserSubscription;
import com.mopo.repository.AiUsageRecordRepository;
import com.mopo.repository.PromotionRepository;
import com.mopo.repository.SubscriptionPlanRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.UserSubscriptionRepository;
import com.mopo.service.AiProviderService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Proves AI metering end to end at the HTTP layer (Phase 2, Workstream 2):
 * a supercut analysis / valuation call records one unit when a real
 * provider responds, records nothing on the heuristic fallback, and a
 * user at their monthly cap gets 429 instead of spending more.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AiUsageMeteringControllerTest {

    private static final String AI_JSON = """
            [{"start_time":5,"end_time":20,"title":"Opening Hook","description":"Strong hook",
              "transcript":"","confidence":0.92,"clip_type":"OPENING_HOOK"}]
            """;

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
    private AiUsageRecordRepository usageRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private AiProviderService aiProviderService;

    private User freeUser;
    private User proUser;

    @BeforeEach
    void setUp() {
        usageRepository.deleteAll();
        subscriptionRepository.deleteAll();
        promotionRepository.deleteAll();
        userRepository.deleteAll();
        planRepository.deleteAll();

        freeUser = new User("Free User", "cap-free@mopo.com", passwordEncoder.encode("password"),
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

        proUser = new User("Pro User", "cap-pro@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Pro Inc");
        proUser.setSubscriptionTier("PRO");
        userRepository.save(proUser);

        UserSubscription proSub = new UserSubscription();
        proSub.setUser(proUser);
        proSub.setPlan(proPlan);
        proSub.setStatus(SubscriptionStatus.ACTIVE);
        proSub.setStripeSubscriptionId("sub_test_meter_pro");
        proSub.setStripeCustomerId("cus_test_meter_pro");
        subscriptionRepository.save(proSub);
    }

    @Test
    @WithMockUser(username = "cap-pro@mopo.com", roles = "B2B_USER")
    void analyzeWithProviderConfiguredRecordsOneUnit() throws Exception {
        when(aiProviderService.isAnyProviderConfigured()).thenReturn(true);
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.of(AI_JSON));

        mockMvc.perform(post("/api/v1/supercuts/analyze").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\": \"https://example.com/video.mp4\"}"))
                .andExpect(status().isOk());

        List<AiUsageRecord> rows = usageRepository.findAll();
        assertEquals(1, rows.size());
        assertEquals(proUser.getId(), rows.get(0).getUser().getId());
        assertEquals(AiFeature.SUPERCUT_ANALYSIS, rows.get(0).getFeature());
        assertEquals(1, rows.get(0).getUnits());
    }

    @Test
    @WithMockUser(username = "cap-free@mopo.com", roles = "B2B_USER")
    void analyzeAtCapReturns429AndSpendsNothing() throws Exception {
        when(aiProviderService.isAnyProviderConfigured()).thenReturn(true);
        when(aiProviderService.sendMessage(anyString(), anyString())).thenReturn(Optional.of(AI_JSON));
        for (int i = 0; i < 5; i++) {
            usageRepository.save(new AiUsageRecord(freeUser, AiFeature.SUPERCUT_ANALYSIS, "CHEAP", 1));
        }

        mockMvc.perform(post("/api/v1/supercuts/analyze").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\": \"https://example.com/video.mp4\"}"))
                .andExpect(status().isTooManyRequests());

        assertEquals(5, usageRepository.findAll().size());
    }

    @Test
    @WithMockUser(username = "cap-pro@mopo.com", roles = "B2B_USER")
    void analyzeWithNoProviderConfiguredRecordsNothing() throws Exception {
        when(aiProviderService.isAnyProviderConfigured()).thenReturn(false);

        mockMvc.perform(post("/api/v1/supercuts/analyze").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\": \"https://example.com/video.mp4\"}"))
                .andExpect(status().isOk());

        assertTrue(usageRepository.findAll().isEmpty());
    }

    @Test
    @WithMockUser(username = "cap-pro@mopo.com", roles = "B2B_USER")
    void valuationCalculateRecordsOneUnit() throws Exception {
        when(aiProviderService.isAnyProviderConfigured()).thenReturn(true);
        when(aiProviderService.sendMessage(anyString(), anyString()))
                .thenReturn(Optional.of("AI valuation summary"));

        mockMvc.perform(post("/api/v1/valuation/calculate").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"genre\": \"Drama\", \"runtimeMinutes\": 120}"))
                .andExpect(status().isOk());

        List<AiUsageRecord> rows = usageRepository.findAll();
        assertEquals(1, rows.size());
        assertEquals(AiFeature.VALUATION_CALCULATION, rows.get(0).getFeature());
    }

    @Test
    @WithMockUser(username = "cap-pro@mopo.com", roles = "B2B_USER")
    void usageEndpointReportsCapAndUsed() throws Exception {
        usageRepository.save(new AiUsageRecord(proUser, AiFeature.SUPERCUT_ANALYSIS, "CHEAP", 1));

        mockMvc.perform(get("/api/v1/ai-usage"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.tier").value("PRO"))
                .andExpect(jsonPath("$.data.monthlyCap").value(500))
                .andExpect(jsonPath("$.data.usedThisMonth").value(1))
                .andExpect(jsonPath("$.data.remaining").value(499));
    }

    @Test
    void usageEndpointRequiresAuth() throws Exception {
        mockMvc.perform(get("/api/v1/ai-usage"))
                .andExpect(status().isUnauthorized());
    }
}
