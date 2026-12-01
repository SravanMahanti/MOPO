package com.mopo.service;

import com.mopo.config.StripeConfig;
import com.mopo.entity.*;
import com.mopo.repository.ProcessedWebhookEventRepository;
import com.mopo.repository.SubscriptionPlanRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.UserSubscriptionRepository;
import com.stripe.model.Subscription;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.HexFormat;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Unit tests for Stripe webhook handling. No real Stripe calls are made:
 * signatures are real HMAC-SHA256 signatures computed locally with a test
 * webhook secret, and the one live Stripe API call in the checkout path
 * ({@code Subscription.retrieve}) is overridden in a test subclass.
 */
@ExtendWith(MockitoExtension.class)
class StripeServiceTest {

    private static final String WEBHOOK_SECRET = "whsec_test_secret_1234567890";
    private static final long PERIOD_START = 1764540000L; // 2026-12-01T00:00:00Z
    private static final long PERIOD_END = 1767225600L;   // 2027-01-01T00:00:00Z
    private static final long NEXT_PERIOD_END = 1769904000L; // 2027-02-01T00:00:00Z

    @Mock
    private StripeConfig stripeConfig;
    @Mock
    private UserRepository userRepository;
    @Mock
    private UserSubscriptionRepository subscriptionRepository;
    @Mock
    private SubscriptionPlanRepository planRepository;
    @Mock
    private ProcessedWebhookEventRepository processedEventRepository;

    private StripeService stripeService;
    private User user;
    private SubscriptionPlan proPlan;

    @BeforeEach
    void setUp() {
        lenient().when(stripeConfig.getWebhookSecret()).thenReturn(WEBHOOK_SECRET);
        stripeService = new StripeService(stripeConfig, userRepository, subscriptionRepository,
                planRepository, processedEventRepository);

        user = new User("Studio", "studio@test.com", "pw", UserRole.B2B_USER, "Studio Inc");
        user.setId(1L);

        proPlan = new SubscriptionPlan();
        proPlan.setId(10L);
        proPlan.setTier(SubscriptionTier.PRO);
        proPlan.setName("Pro");
        proPlan.setStripePriceId("price_test_pro");
        proPlan.setMonthlyPriceUsd(new BigDecimal("299.00"));
        proPlan.setAiValuation(true);
        proPlan.setAdvancedAnalytics(true);
        proPlan.setActive(true);
    }

    // ============ checkout.session.completed ============

    @Test
    void checkoutCreatesSubscriptionWithStripePeriod() {
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(planRepository.findById(10L)).thenReturn(Optional.of(proPlan));
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.empty());
        when(processedEventRepository.existsByEventId("evt_checkout_1")).thenReturn(false);

        StripeService service = serviceWithFakeSubscription(fakeStripeSubscription(PERIOD_START, PERIOD_END));
        service.handleWebhookEvent(checkoutCompletedJson("evt_checkout_1"), signedHeader(checkoutCompletedJson("evt_checkout_1")));

        ArgumentCaptor<UserSubscription> captor = ArgumentCaptor.forClass(UserSubscription.class);
        verify(subscriptionRepository).save(captor.capture());
        UserSubscription saved = captor.getValue();
        assertEquals(SubscriptionStatus.ACTIVE, saved.getStatus());
        assertEquals("sub_test_1", saved.getStripeSubscriptionId());
        assertEquals(toLocalDateTime(PERIOD_START), saved.getCurrentPeriodStart());
        assertEquals(toLocalDateTime(PERIOD_END), saved.getCurrentPeriodEnd());
        // The period is Stripe's, not now + 1 month.
        assertNotEquals(LocalDateTime.now().plusMonths(1).toLocalDate(), saved.getCurrentPeriodEnd().toLocalDate());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("PRO", userCaptor.getValue().getSubscriptionTier());

        ArgumentCaptor<ProcessedWebhookEvent> eventCaptor = ArgumentCaptor.forClass(ProcessedWebhookEvent.class);
        verify(processedEventRepository).save(eventCaptor.capture());
        assertEquals("evt_checkout_1", eventCaptor.getValue().getEventId());
    }

    @Test
    void retriedCheckoutDoesNotCreateSecondSubscription() {
        String payload = checkoutCompletedJson("evt_checkout_1");
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(planRepository.findById(10L)).thenReturn(Optional.of(proPlan));
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.empty());
        when(processedEventRepository.existsByEventId("evt_checkout_1")).thenReturn(false, true);

        StripeService service = serviceWithFakeSubscription(fakeStripeSubscription(PERIOD_START, PERIOD_END));
        String header = signedHeader(payload);
        service.handleWebhookEvent(payload, header);
        service.handleWebhookEvent(payload, header); // Stripe retry of the same event

        verify(subscriptionRepository, times(1)).save(any(UserSubscription.class));
        verify(userRepository, times(1)).save(any(User.class));
        verify(processedEventRepository, times(1)).save(any(ProcessedWebhookEvent.class));
    }

    @Test
    void checkoutUpsertsWhenSubscriptionRowAlreadyExists() {
        // Same Stripe subscription, different event ID: the event-ID dedup
        // cannot help here, so the upsert by stripeSubscriptionId must.
        UserSubscription existing = new UserSubscription();
        existing.setId(42L);
        existing.setUser(user);
        existing.setPlan(proPlan);
        existing.setStatus(SubscriptionStatus.ACTIVE);
        existing.setStripeSubscriptionId("sub_test_1");

        when(userRepository.findById(1L)).thenReturn(Optional.of(user));
        when(planRepository.findById(10L)).thenReturn(Optional.of(proPlan));
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.of(existing));
        when(processedEventRepository.existsByEventId("evt_checkout_2")).thenReturn(false);

        StripeService service = serviceWithFakeSubscription(fakeStripeSubscription(PERIOD_START, PERIOD_END));
        String payload = checkoutCompletedJson("evt_checkout_2");
        service.handleWebhookEvent(payload, signedHeader(payload));

        ArgumentCaptor<UserSubscription> captor = ArgumentCaptor.forClass(UserSubscription.class);
        verify(subscriptionRepository, times(1)).save(captor.capture());
        assertEquals(42L, captor.getValue().getId(), "must update the existing row, not insert a second one");
    }

    // ============ customer.subscription.updated ============

    @Test
    void subscriptionUpdatedAppliesStripePeriod() {
        UserSubscription existing = existingSubscription(SubscriptionStatus.ACTIVE);
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.of(existing));
        when(processedEventRepository.existsByEventId("evt_subupd_1")).thenReturn(false);

        String payload = subscriptionUpdatedJson("evt_subupd_1", "active", PERIOD_START, PERIOD_END);
        stripeService.handleWebhookEvent(payload, signedHeader(payload));

        ArgumentCaptor<UserSubscription> captor = ArgumentCaptor.forClass(UserSubscription.class);
        verify(subscriptionRepository).save(captor.capture());
        assertEquals(toLocalDateTime(PERIOD_START), captor.getValue().getCurrentPeriodStart());
        assertEquals(toLocalDateTime(PERIOD_END), captor.getValue().getCurrentPeriodEnd());
        assertEquals(SubscriptionStatus.ACTIVE, captor.getValue().getStatus());
    }

    // ============ invoice.paid ============

    @Test
    void invoicePaidExtendsPeriodAndReactivatesPastDue() {
        UserSubscription existing = existingSubscription(SubscriptionStatus.PAST_DUE);
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.of(existing));
        when(processedEventRepository.existsByEventId("evt_invpaid_1")).thenReturn(false);

        String payload = invoicePaidJson("evt_invpaid_1", PERIOD_END, NEXT_PERIOD_END);
        stripeService.handleWebhookEvent(payload, signedHeader(payload));

        ArgumentCaptor<UserSubscription> captor = ArgumentCaptor.forClass(UserSubscription.class);
        verify(subscriptionRepository, times(1)).save(captor.capture());
        UserSubscription saved = captor.getValue();
        assertSame(existing, saved, "invoice.paid must update the existing row, never create a new one");
        assertEquals(SubscriptionStatus.ACTIVE, saved.getStatus());
        assertEquals(toLocalDateTime(PERIOD_END), saved.getCurrentPeriodStart());
        assertEquals(toLocalDateTime(NEXT_PERIOD_END), saved.getCurrentPeriodEnd());

        ArgumentCaptor<User> userCaptor = ArgumentCaptor.forClass(User.class);
        verify(userRepository).save(userCaptor.capture());
        assertEquals("PRO", userCaptor.getValue().getSubscriptionTier());
    }

    @Test
    void invoicePaidForUnknownSubscriptionCreatesNothing() {
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.empty());
        when(processedEventRepository.existsByEventId("evt_invpaid_1")).thenReturn(false);

        String payload = invoicePaidJson("evt_invpaid_1", PERIOD_END, NEXT_PERIOD_END);
        stripeService.handleWebhookEvent(payload, signedHeader(payload));

        verify(subscriptionRepository, never()).save(any(UserSubscription.class));
        verify(userRepository, never()).save(any(User.class));
    }

    @Test
    void invoicePaidDoesNotResurrectCancelledSubscription() {
        UserSubscription existing = existingSubscription(SubscriptionStatus.CANCELLED);
        when(subscriptionRepository.findByStripeSubscriptionId("sub_test_1")).thenReturn(Optional.of(existing));
        when(processedEventRepository.existsByEventId("evt_invpaid_1")).thenReturn(false);

        String payload = invoicePaidJson("evt_invpaid_1", PERIOD_END, NEXT_PERIOD_END);
        stripeService.handleWebhookEvent(payload, signedHeader(payload));

        verify(subscriptionRepository, never()).save(any(UserSubscription.class));
    }

    // ============ signature verification ============

    @Test
    void invalidSignatureIsRejected() {
        String payload = checkoutCompletedJson("evt_checkout_1");
        assertThrows(IllegalArgumentException.class,
                () -> stripeService.handleWebhookEvent(payload, "t=123,v1=deadbeef"));
        verifyNoInteractions(subscriptionRepository, userRepository, planRepository, processedEventRepository);
    }

    // ============ helpers ============

    private StripeService serviceWithFakeSubscription(Subscription fake) {
        return new StripeService(stripeConfig, userRepository, subscriptionRepository,
                planRepository, processedEventRepository) {
            @Override
            protected Subscription retrieveSubscription(String subscriptionId) {
                assertEquals("sub_test_1", subscriptionId);
                return fake;
            }
        };
    }

    private Subscription fakeStripeSubscription(long periodStart, long periodEnd) {
        Subscription sub = new Subscription();
        sub.setCurrentPeriodStart(periodStart);
        sub.setCurrentPeriodEnd(periodEnd);
        return sub;
    }

    private UserSubscription existingSubscription(SubscriptionStatus status) {
        UserSubscription sub = new UserSubscription();
        sub.setId(42L);
        sub.setUser(user);
        sub.setPlan(proPlan);
        sub.setStatus(status);
        sub.setStripeSubscriptionId("sub_test_1");
        sub.setStripeCustomerId("cus_test_1");
        return sub;
    }

    private static LocalDateTime toLocalDateTime(long epochSeconds) {
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), ZoneId.systemDefault());
    }

    /** Computes a real Stripe-style signature header for the payload. */
    private String signedHeader(String payload) {
        try {
            long timestamp = Instant.now().getEpochSecond();
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(WEBHOOK_SECRET.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            byte[] sig = mac.doFinal((timestamp + "." + payload).getBytes(StandardCharsets.UTF_8));
            return "t=" + timestamp + ",v1=" + HexFormat.of().formatHex(sig);
        } catch (Exception e) {
            throw new IllegalStateException("failed to sign test webhook payload", e);
        }
    }

    private String checkoutCompletedJson(String eventId) {
        // api_version must match the stripe-java SDK's integration version
        // (2024-12-18.acacia in stripe-java 28.2.0): EventDataObjectDeserializer
        // refuses to deserialize the data object otherwise (NPE / version
        // mismatch). Real Stripe events carry the endpoint's API version.
        return """
                {"id":"%s","object":"event","api_version":"2024-12-18.acacia","created":1764540000,"type":"checkout.session.completed",
                 "data":{"object":{"id":"cs_test_1","object":"checkout.session",
                 "customer":"cus_test_1","subscription":"sub_test_1",
                 "metadata":{"user_id":"1","plan_id":"10"}}}}""".formatted(eventId);
    }

    private String subscriptionUpdatedJson(String eventId, String status, long periodStart, long periodEnd) {
        return """
                {"id":"%s","object":"event","api_version":"2024-12-18.acacia","created":1764540000,"type":"customer.subscription.updated",
                 "data":{"object":{"id":"sub_test_1","object":"subscription",
                 "customer":"cus_test_1","status":"%s",
                 "current_period_start":%d,"current_period_end":%d,
                 "cancel_at_period_end":false}}}""".formatted(eventId, status, periodStart, periodEnd);
    }

    private String invoicePaidJson(String eventId, long periodStart, long periodEnd) {
        return """
                {"id":"%s","object":"event","api_version":"2024-12-18.acacia","created":1764540000,"type":"invoice.paid",
                 "data":{"object":{"id":"in_test_1","object":"invoice",
                 "customer":"cus_test_1","subscription":"sub_test_1","status":"paid",
                 "period_start":%d,"period_end":%d}}}""".formatted(eventId, periodStart, periodEnd);
    }
}
