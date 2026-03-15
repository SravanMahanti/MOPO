package com.mopo.service;

import com.mopo.config.StripeConfig;
import com.mopo.entity.*;
import com.mopo.repository.SubscriptionPlanRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.UserSubscriptionRepository;
import com.stripe.exception.SignatureVerificationException;
import com.stripe.exception.StripeException;
import com.stripe.model.*;
import com.stripe.model.checkout.Session;
import com.stripe.net.Webhook;
import com.stripe.param.CustomerCreateParams;
import com.stripe.param.checkout.SessionCreateParams;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

@Service
public class StripeService {

    private static final Logger log = LoggerFactory.getLogger(StripeService.class);

    private final StripeConfig stripeConfig;
    private final UserRepository userRepository;
    private final UserSubscriptionRepository subscriptionRepository;
    private final SubscriptionPlanRepository planRepository;

    public StripeService(StripeConfig stripeConfig,
                         UserRepository userRepository,
                         UserSubscriptionRepository subscriptionRepository,
                         SubscriptionPlanRepository planRepository) {
        this.stripeConfig = stripeConfig;
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
    }

    public String createCheckoutSession(User user, SubscriptionPlan plan) throws StripeException {
        if (!stripeConfig.isEnabled()) {
            throw new IllegalStateException("Stripe billing is not enabled");
        }

        String customerId = getOrCreateStripeCustomer(user);

        SessionCreateParams params = SessionCreateParams.builder()
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setCustomer(customerId)
                .setSuccessUrl(stripeConfig.getSuccessUrl())
                .setCancelUrl(stripeConfig.getCancelUrl())
                .addLineItem(SessionCreateParams.LineItem.builder()
                        .setPrice(plan.getStripePriceId())
                        .setQuantity(1L)
                        .build())
                .putMetadata("user_id", user.getId().toString())
                .putMetadata("plan_id", plan.getId().toString())
                .build();

        Session session = Session.create(params);
        return session.getUrl();
    }

    private String getOrCreateStripeCustomer(User user) throws StripeException {
        if (user.getStripeCustomerId() != null && !user.getStripeCustomerId().isBlank()) {
            return user.getStripeCustomerId();
        }

        CustomerCreateParams params = CustomerCreateParams.builder()
                .setEmail(user.getEmail())
                .setName(user.getName())
                .putMetadata("user_id", user.getId().toString())
                .build();

        Customer customer = Customer.create(params);
        user.setStripeCustomerId(customer.getId());
        userRepository.save(user);
        return customer.getId();
    }

    @Transactional
    public void handleWebhookEvent(String payload, String sigHeader) {
        Event event;
        try {
            event = Webhook.constructEvent(payload, sigHeader, stripeConfig.getWebhookSecret());
        } catch (SignatureVerificationException e) {
            log.error("Stripe webhook signature verification failed", e);
            throw new IllegalArgumentException("Invalid Stripe signature");
        } catch (Exception e) {
            log.error("Error parsing Stripe webhook event", e);
            throw new IllegalArgumentException("Invalid webhook payload");
        }

        String eventType = event.getType();
        log.info("Processing Stripe event: {}", eventType);

        switch (eventType) {
            case "checkout.session.completed" -> handleCheckoutCompleted(event);
            case "customer.subscription.updated" -> handleSubscriptionUpdated(event);
            case "customer.subscription.deleted" -> handleSubscriptionDeleted(event);
            case "invoice.payment_failed" -> handlePaymentFailed(event);
            default -> log.debug("Unhandled Stripe event type: {}", eventType);
        }
    }

    private void handleCheckoutCompleted(Event event) {
        Session session = (Session) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (session == null) return;

        String userId = session.getMetadata().get("user_id");
        String planId = session.getMetadata().get("plan_id");
        if (userId == null || planId == null) return;

        User user = userRepository.findById(Long.parseLong(userId)).orElse(null);
        SubscriptionPlan plan = planRepository.findById(Long.parseLong(planId)).orElse(null);
        if (user == null || plan == null) return;

        UserSubscription subscription = new UserSubscription();
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStripeSubscriptionId(session.getSubscription());
        subscription.setStripeCustomerId(session.getCustomer());
        subscription.setCurrentPeriodStart(LocalDateTime.now());
        subscription.setCurrentPeriodEnd(LocalDateTime.now().plusMonths(1));
        subscriptionRepository.save(subscription);

        user.setSubscriptionTier(plan.getTier().name());
        userRepository.save(user);

        log.info("Subscription created for user {} on plan {}", user.getEmail(), plan.getTier());
    }

    private void handleSubscriptionUpdated(Event event) {
        Subscription stripeSubscription = (Subscription) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (stripeSubscription == null) return;

        Optional<UserSubscription> optSub = subscriptionRepository
                .findByStripeSubscriptionId(stripeSubscription.getId());
        if (optSub.isEmpty()) return;

        UserSubscription subscription = optSub.get();
        subscription.setStatus(mapStripeStatus(stripeSubscription.getStatus()));
        subscription.setCurrentPeriodStart(toLocalDateTime(stripeSubscription.getCurrentPeriodStart()));
        subscription.setCurrentPeriodEnd(toLocalDateTime(stripeSubscription.getCurrentPeriodEnd()));

        if (stripeSubscription.getCancelAtPeriodEnd()) {
            subscription.setCancelledAt(LocalDateTime.now());
        }

        subscriptionRepository.save(subscription);

        User user = subscription.getUser();
        if (subscription.isActive()) {
            user.setSubscriptionTier(subscription.getPlan().getTier().name());
        }
        userRepository.save(user);
    }

    private void handleSubscriptionDeleted(Event event) {
        Subscription stripeSubscription = (Subscription) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (stripeSubscription == null) return;

        Optional<UserSubscription> optSub = subscriptionRepository
                .findByStripeSubscriptionId(stripeSubscription.getId());
        if (optSub.isEmpty()) return;

        UserSubscription subscription = optSub.get();
        subscription.setStatus(SubscriptionStatus.CANCELLED);
        subscription.setCancelledAt(LocalDateTime.now());
        subscriptionRepository.save(subscription);

        User user = subscription.getUser();
        user.setSubscriptionTier(SubscriptionTier.FREE.name());
        userRepository.save(user);

        log.info("Subscription cancelled for user {}", user.getEmail());
    }

    private void handlePaymentFailed(Event event) {
        Invoice invoice = (Invoice) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (invoice == null || invoice.getSubscription() == null) return;

        Optional<UserSubscription> optSub = subscriptionRepository
                .findByStripeSubscriptionId(invoice.getSubscription());
        if (optSub.isEmpty()) return;

        UserSubscription subscription = optSub.get();
        subscription.setStatus(SubscriptionStatus.PAST_DUE);
        subscriptionRepository.save(subscription);

        log.warn("Payment failed for subscription {}", subscription.getStripeSubscriptionId());
    }

    public Optional<UserSubscription> getActiveSubscription(Long userId) {
        return subscriptionRepository.findByUserIdAndStatusIn(userId,
                List.of(SubscriptionStatus.ACTIVE, SubscriptionStatus.TRIALING));
    }

    public List<SubscriptionPlan> getAvailablePlans() {
        return planRepository.findByActiveTrueOrderByMonthlyPriceUsdAsc();
    }

    private SubscriptionStatus mapStripeStatus(String status) {
        return switch (status) {
            case "active" -> SubscriptionStatus.ACTIVE;
            case "past_due" -> SubscriptionStatus.PAST_DUE;
            case "canceled" -> SubscriptionStatus.CANCELLED;
            case "trialing" -> SubscriptionStatus.TRIALING;
            default -> SubscriptionStatus.INCOMPLETE;
        };
    }

    private LocalDateTime toLocalDateTime(Long epochSeconds) {
        if (epochSeconds == null) return null;
        return LocalDateTime.ofInstant(Instant.ofEpochSecond(epochSeconds), ZoneId.systemDefault());
    }
}
