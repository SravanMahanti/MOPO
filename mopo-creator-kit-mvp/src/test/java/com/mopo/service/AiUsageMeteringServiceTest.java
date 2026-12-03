package com.mopo.service;

import com.mopo.entity.AiFeature;
import com.mopo.entity.AiUsageRecord;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.AiUsageRecordRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Proves the monthly AI caps (Phase 2, Workstream 2): the configured
 * defaults are FREE 5 / STARTER 50 / PRO 500 / ENTERPRISE unlimited,
 * the window is the current calendar month, and a user at their cap gets
 * a 429 from requireAllowance.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class AiUsageMeteringServiceTest {

    @Autowired
    private AiUsageMeteringService meteringService;

    @Autowired
    private AiUsageRecordRepository usageRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User freeUser;
    private User enterpriseUser;

    @BeforeEach
    void setUp() {
        usageRepository.deleteAll();
        userRepository.deleteAll();

        freeUser = new User("Free User", "meter-free@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Free Inc");
        freeUser.setSubscriptionTier("FREE");
        userRepository.save(freeUser);

        enterpriseUser = new User("Ent User", "meter-ent@mopo.com", passwordEncoder.encode("password"),
                UserRole.B2B_USER, "Ent Inc");
        enterpriseUser.setSubscriptionTier("ENTERPRISE");
        userRepository.save(enterpriseUser);
    }

    @Test
    void capsAreTheDocumentedDefaults() {
        assertEquals(5, meteringService.capFor(SubscriptionTier.FREE));
        assertEquals(50, meteringService.capFor(SubscriptionTier.STARTER));
        assertEquals(500, meteringService.capFor(SubscriptionTier.PRO));
        assertEquals(-1, meteringService.capFor(SubscriptionTier.ENTERPRISE));
    }

    @Test
    void freeUserUnderCapPassesAndUsageCounts() {
        for (int i = 0; i < 4; i++) {
            meteringService.recordUsage(freeUser, AiFeature.SUPERCUT_ANALYSIS);
        }
        assertDoesNotThrow(() -> meteringService.requireAllowance(freeUser, AiFeature.SUPERCUT_ANALYSIS));

        AiUsageMeteringService.MonthlyUsage usage = meteringService.getUsage(freeUser);
        assertEquals(SubscriptionTier.FREE, usage.tier());
        assertEquals(5, usage.cap());
        assertEquals(4, usage.used());
        assertEquals(1, usage.remaining());
        assertEquals(4L, usage.byFeature().get(AiFeature.SUPERCUT_ANALYSIS));
    }

    @Test
    void freeUserAtCapGets429() {
        for (int i = 0; i < 5; i++) {
            meteringService.recordUsage(freeUser, AiFeature.SUPERCUT_ANALYSIS);
        }
        ResponseStatusException e = assertThrows(ResponseStatusException.class,
                () -> meteringService.requireAllowance(freeUser, AiFeature.SUPERCUT_ANALYSIS));
        assertEquals(HttpStatus.TOO_MANY_REQUESTS, e.getStatusCode());
        assertTrue(e.getReason().contains("5/5"));
        assertTrue(e.getReason().contains("resets"));
    }

    @Test
    void enterpriseIsUnlimited() {
        for (int i = 0; i < 200; i++) {
            meteringService.recordUsage(enterpriseUser, AiFeature.VALUATION_CALCULATION);
        }
        assertDoesNotThrow(() -> meteringService.requireAllowance(enterpriseUser, AiFeature.VALUATION_CALCULATION));
        AiUsageMeteringService.MonthlyUsage usage = meteringService.getUsage(enterpriseUser);
        assertEquals(-1, usage.cap());
        assertEquals(-1, usage.remaining());
        assertEquals(200, usage.used());
    }

    @Test
    void lastMonthsUsageDoesNotCount() {
        AiUsageRecord stale = new AiUsageRecord(freeUser, AiFeature.SUPERCUT_ANALYSIS, "CHEAP", 1);
        stale.setCreatedAt(LocalDateTime.now().minusMonths(1));
        usageRepository.save(stale);

        AiUsageMeteringService.MonthlyUsage usage = meteringService.getUsage(freeUser);
        assertEquals(0, usage.used());
        assertDoesNotThrow(() -> meteringService.requireAllowance(freeUser, AiFeature.SUPERCUT_ANALYSIS));
    }

    @Test
    void usageSplitsByFeature() {
        meteringService.recordUsage(freeUser, AiFeature.SUPERCUT_ANALYSIS);
        meteringService.recordUsage(freeUser, AiFeature.VALUATION_CALCULATION);
        meteringService.recordUsage(freeUser, AiFeature.DEAL_GRADING);

        AiUsageMeteringService.MonthlyUsage usage = meteringService.getUsage(freeUser);
        assertEquals(3, usage.used());
        assertEquals(1L, usage.byFeature().get(AiFeature.SUPERCUT_ANALYSIS));
        assertEquals(1L, usage.byFeature().get(AiFeature.VALUATION_CALCULATION));
        assertEquals(1L, usage.byFeature().get(AiFeature.DEAL_GRADING));
    }
}
