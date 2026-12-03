package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for the server-side tier gate. The feature map under test is
 * the seeded plan definition (Flyway V6): AI valuation and advanced
 * analytics are on for PRO/ENTERPRISE only; STARTER has neither.
 */
@ExtendWith(MockitoExtension.class)
class TierGateServiceTest {

    @Mock
    private UserRepository userRepository;
    @Mock
    private StripeService stripeService;
    @Mock
    private Authentication authentication;

    private TierGateService tierGateService;

    @BeforeEach
    void setUp() {
        tierGateService = new TierGateService(userRepository, stripeService);
    }

    @Test
    void freeUserGets402ForAiValuation() {
        User free = userWithTier(1L, "free@test.com", null);
        when(authentication.getName()).thenReturn("free@test.com");
        when(userRepository.findByEmail("free@test.com")).thenReturn(Optional.of(free));
        when(stripeService.getActiveSubscription(1L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAiValuation(authentication));
        assertEquals(HttpStatus.PAYMENT_REQUIRED, ex.getStatusCode());
    }

    @Test
    void freeUserGets402ForAdvancedAnalytics() {
        User free = userWithTier(1L, "free@test.com", "FREE");
        when(authentication.getName()).thenReturn("free@test.com");
        when(userRepository.findByEmail("free@test.com")).thenReturn(Optional.of(free));
        when(stripeService.getActiveSubscription(1L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAdvancedAnalytics(authentication));
        assertEquals(HttpStatus.PAYMENT_REQUIRED, ex.getStatusCode());
    }

    @Test
    void starterUserGets402ForAiValuation() {
        User starter = userWithTier(3L, "starter@test.com", "STARTER");
        when(authentication.getName()).thenReturn("starter@test.com");
        when(userRepository.findByEmail("starter@test.com")).thenReturn(Optional.of(starter));
        when(stripeService.getActiveSubscription(3L))
                .thenReturn(Optional.of(activeSubscription(starter, plan(SubscriptionTier.STARTER, false, false))));

        assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAiValuation(authentication));
        assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAdvancedAnalytics(authentication));
    }

    @Test
    void proUserPassesBothGates() {
        User pro = userWithTier(2L, "pro@test.com", "PRO");
        when(authentication.getName()).thenReturn("pro@test.com");
        when(userRepository.findByEmail("pro@test.com")).thenReturn(Optional.of(pro));
        when(stripeService.getActiveSubscription(2L))
                .thenReturn(Optional.of(activeSubscription(pro, plan(SubscriptionTier.PRO, true, true))));

        assertDoesNotThrow(() -> tierGateService.requireAiValuation(authentication));
        assertDoesNotThrow(() -> tierGateService.requireAdvancedAnalytics(authentication));
        assertDoesNotThrow(() -> tierGateService.requireTier(authentication, SubscriptionTier.PRO));
    }

    @Test
    void enterpriseUserPassesViaStoredTierWithoutSubscriptionRow() {
        // Fallback path: no active subscription row, tier stored on the user.
        User ent = userWithTier(4L, "ent@test.com", "ENTERPRISE");
        when(authentication.getName()).thenReturn("ent@test.com");
        when(userRepository.findByEmail("ent@test.com")).thenReturn(Optional.of(ent));
        when(stripeService.getActiveSubscription(4L)).thenReturn(Optional.empty());

        assertDoesNotThrow(() -> tierGateService.requireAiValuation(authentication));
        assertDoesNotThrow(() -> tierGateService.requireAdvancedAnalytics(authentication));
    }

    @Test
    void activeSubscriptionTierWinsOverStoredTier() {
        User user = userWithTier(5L, "mixed@test.com", "FREE");
        when(stripeService.getActiveSubscription(5L))
                .thenReturn(Optional.of(activeSubscription(user, plan(SubscriptionTier.PRO, true, true))));

        assertEquals(SubscriptionTier.PRO, tierGateService.getEffectiveTier(user));
        assertTrue(tierGateService.hasAiValuation(user));
    }

    @Test
    void unauthenticatedCallerGets401() {
        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAiValuation(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex.getStatusCode());

        ResponseStatusException ex2 = assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireAdvancedAnalytics(null));
        assertEquals(HttpStatus.UNAUTHORIZED, ex2.getStatusCode());
    }

    @Test
    void requireTierRejectsBelowMinimum() {
        User starter = userWithTier(3L, "starter@test.com", "STARTER");
        when(authentication.getName()).thenReturn("starter@test.com");
        when(userRepository.findByEmail("starter@test.com")).thenReturn(Optional.of(starter));
        when(stripeService.getActiveSubscription(3L)).thenReturn(Optional.empty());

        ResponseStatusException ex = assertThrows(ResponseStatusException.class,
                () -> tierGateService.requireTier(authentication, SubscriptionTier.PRO));
        assertEquals(HttpStatus.PAYMENT_REQUIRED, ex.getStatusCode());
        assertDoesNotThrow(() -> tierGateService.requireTier(authentication, SubscriptionTier.STARTER));
        assertDoesNotThrow(() -> tierGateService.requireTier(authentication, SubscriptionTier.FREE));
    }

    private User userWithTier(Long id, String email, String tier) {
        User user = new User("Test", email, "pw", UserRole.B2B_USER, "Test Inc");
        user.setId(id);
        user.setSubscriptionTier(tier);
        return user;
    }

    private SubscriptionPlan plan(SubscriptionTier tier, boolean aiValuation, boolean advancedAnalytics) {
        SubscriptionPlan plan = new SubscriptionPlan();
        plan.setTier(tier);
        plan.setMonthlyPriceUsd(new BigDecimal("299.00"));
        plan.setAiValuation(aiValuation);
        plan.setAdvancedAnalytics(advancedAnalytics);
        plan.setActive(true);
        return plan;
    }

    private UserSubscription activeSubscription(User user, SubscriptionPlan plan) {
        UserSubscription sub = new UserSubscription();
        sub.setUser(user);
        sub.setPlan(plan);
        sub.setStatus(SubscriptionStatus.ACTIVE);
        sub.setStripeSubscriptionId("sub_test_1");
        return sub;
    }
}
