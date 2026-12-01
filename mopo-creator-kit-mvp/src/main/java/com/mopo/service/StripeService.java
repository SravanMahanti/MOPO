package com.mopo.service;

import com.mopo.config.StripeConfig;
import com.mopo.entity.*;
import com.mopo.repository.ProcessedWebhookEventRepository;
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
    private final ProcessedWebhookEventRepository processedEventRepository;

    public StripeService(StripeConfig stripeConfig,
                         UserRepository userRepository,
                         UserSubscriptionRepository subscriptionRepository,
                         SubscriptionPlanRepository planRepository,
                         ProcessedWebhookEventRepository processedEventRepository) {
        this.stripeConfig = stripeConfig;
        this.userRepository = userRepository;
        this.subscriptionRepository = subscriptionRepository;
        this.planRepository = planRepository;
        this.processedEventRepository = processedEventRepository;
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
        String eventId = event.getId();

        // Idempotency (Phase 1): Stripe retries any delivery that did not return
        // 2xx, so the same event ID can arrive twice. Skip already-processed
        // events before doing any work. The event row is recorded only after
        // successful processing, so a delivery that fails midway (e.g. the
        // Stripe API is unreachable while fetching the subscription period)
        // is retried and processed normally. The UNIQUE constraint on
        // processed_webhook_event.event_id is the backstop for two identical
        // deliveries processed concurrently: the loser's transaction rolls
        // back, including any subscription row it created.
        if (eventId != null && processedEventRepository.existsByEventId(eventId)) {
            log.info("Duplicate Stripe event {} ({}), already processed — skipping", eventId, eventType);
            return;
        }

        log.info("Processing Stripe event: {} ({})", eventType, eventId);

        switch (eventType) {
            case "checkout.session.completed" -> handleCheckoutCompleted(event);
            case "customer.subscription.created", "customer.subscription.updated" -> handleSubscriptionUpdated(event);
            case "customer.subscription.deleted" -> handleSubscriptionDeleted(event);
            case "invoice.paid" -> handleInvoicePaid(event);
            case "invoice.payment_failed" -> handlePaymentFailed(event);
            default -> log.debug("Unhandled Stripe event type: {}", eventType);
        }

        if (eventId != null) {
            processedEventRepository.save(new ProcessedWebhookEvent(eventId, eventType));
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

        // Upsert by Stripe subscription ID: a retried checkout must never
        // create a second UserSubscription row for the same subscription,
        // even if the event-ID dedup above were somehow bypassed.
        String stripeSubscriptionId = session.getSubscription();
        UserSubscription subscription = stripeSubscriptionId != null
                ? subscriptionRepository.findByStripeSubscriptionId(stripeSubscriptionId)
                        .orElseGet(UserSubscription::new)
                : new UserSubscription();
        boolean isNew = subscription.getId() == null;
        subscription.setUser(user);
        subscription.setPlan(plan);
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setStripeSubscriptionId(stripeSubscriptionId);
        subscription.setStripeCustomerId(session.getCustomer());

        // Billing period comes from Stripe, not from now + 1 month: the
        // checkout Session itself carries no period, so fetch the Subscription
        // object Stripe just created. If Stripe is unreachable the exception
        // propagates, the webhook returns 500, Stripe retries the delivery,
        // and the event-ID dedup above guarantees the retry is safe. A
        // customer.subscription.updated event follows the checkout anyway and
        // fills the period in if this fetch ever returns nothing.
        if (stripeSubscriptionId != null) {
            try {
                Subscription stripeSubscription = retrieveSubscription(stripeSubscriptionId);
                if (stripeSubscription != null) {
                    subscription.setCurrentPeriodStart(toLocalDateTime(stripeSubscription.getCurrentPeriodStart()));
                    subscription.setCurrentPeriodEnd(toLocalDateTime(stripeSubscription.getCurrentPeriodEnd()));
                }
            } catch (StripeException e) {
                log.error("Failed to retrieve Stripe subscription {} for checkout, will rely on retry",
                        stripeSubscriptionId, e);
                throw new IllegalStateException("Failed to retrieve Stripe subscription " + stripeSubscriptionId, e);
            }
        }
        subscriptionRepository.save(subscription);

        user.setSubscriptionTier(plan.getTier().name());
        userRepository.save(user);

        log.info("Subscription {} for user {} on plan {}", isNew ? "created" : "updated",
                user.getEmail(), plan.getTier());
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

    private void handleInvoicePaid(Event event) {
        Invoice invoice = (Invoice) event.getDataObjectDeserializer()
                .getObject().orElse(null);
        if (invoice == null || invoice.getSubscription() == null) return;

        Optional<UserSubscription> optSub = subscriptionRepository
                .findByStripeSubscriptionId(invoice.getSubscription());
        if (optSub.isEmpty()) {
            // Never create a subscription from an invoice: the subscription
            // is created by checkout.session.completed (or updated by
            // customer.subscription.*). An invoice for an unknown
            // subscription means the checkout event was missed — log it
            // rather than inventing a row with no plan.
            log.warn("invoice.paid for unknown subscription {}", invoice.getSubscription());
            return;
        }

        UserSubscription subscription = optSub.get();
        if (subscription.getStatus() == SubscriptionStatus.CANCELLED) {
            // A cancelled subscription must not be resurrected by a payment
            // event (e.g. a final invoice); leave it cancelled.
            log.warn("invoice.paid for cancelled subscription {}, leaving cancelled",
                    subscription.getStripeSubscriptionId());
            return;
        }

        // A paid invoice means the current period is paid for: the
        // subscription is ACTIVE for exactly the period Stripe billed, taken
        // from the invoice — not from now + 1 month. This also recovers a
        // PAST_DUE subscription after a successful retry payment.
        subscription.setStatus(SubscriptionStatus.ACTIVE);
        subscription.setCurrentPeriodStart(toLocalDateTime(invoice.getPeriodStart()));
        subscription.setCurrentPeriodEnd(toLocalDateTime(invoice.getPeriodEnd()));
        subscriptionRepository.save(subscription);

        User user = subscription.getUser();
        user.setSubscriptionTier(subscription.getPlan().getTier().name());
        userRepository.save(user);

        log.info("Invoice paid for subscription {}, period now {} to {}",
                subscription.getStripeSubscriptionId(),
                subscription.getCurrentPeriodStart(), subscription.getCurrentPeriodEnd());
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

    /**
     * Fetches a Subscription from the Stripe API. Separated from
     * {@link #handleCheckoutCompleted} so tests can override it without
     * mocking Stripe's static API or making a real network call; production
     * behaviour is a plain {@code Subscription.retrieve(id)}.
     */
    protected Subscription retrieveSubscription(String subscriptionId) throws StripeException {
        return Subscription.retrieve(subscriptionId);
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
