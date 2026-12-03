package com.mopo.service;

import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.SubscriptionTier;
import com.mopo.entity.User;
import com.mopo.entity.UserSubscription;
import com.mopo.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

/**
 * Server-side enforcement of the subscription-tier feature map.
 *
 * <p>The tier features are defined by the seeded plans (Flyway V6, unchanged
 * by Phase 1):
 * <pre>
 *   FREE ($0):       piracy detection off, AI valuation off, advanced analytics off
 *   STARTER ($99):   piracy detection on,  AI valuation off, advanced analytics off
 *   PRO ($299):      all three on
 *   ENTERPRISE ($999): all three on
 * </pre>
 * So the genuinely PRO-only features are <b>AI valuation</b>
 * ({@code ai_valuation}) and <b>advanced analytics</b>
 * ({@code advanced_analytics}); piracy detection is STARTER-and-up and is
 * therefore NOT gated here. The checks read the feature flags off the
 * user's <i>active</i> subscription plan rather than hard-coding tier names,
 * so a future plan change follows the plan row. When the user has no active
 * subscription row, the tier stored on the user (set by the Stripe webhook
 * handlers) is used as the fallback.
 *
 * <p>Gated endpoints answer {@code 402 Payment Required} when the caller's
 * tier lacks the feature — the caller is authenticated but must upgrade —
 * and {@code 401 Unauthorized} when there is no authenticated user at all.
 * The checks must run <i>before</i> the controller's {@code try} block:
 * the controllers catch {@code Exception} and would otherwise turn the
 * 402 into a 500.
 */
@Service
public class TierGateService {

    private final UserRepository userRepository;
    private final StripeService stripeService;

    public TierGateService(UserRepository userRepository, StripeService stripeService) {
        this.userRepository = userRepository;
        this.stripeService = stripeService;
    }

    /** AI valuation (PRO/ENTERPRISE): POST /api/v1/valuation/calculate, /grade-deal. */
    public void requireAiValuation(Authentication authentication) {
        User user = requireUser(authentication);
        if (!hasAiValuation(user)) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "AI valuation requires a PRO or ENTERPRISE subscription");
        }
    }

    /** Advanced analytics (PRO/ENTERPRISE): GET /api/v1/analytics/dashboard. */
    public void requireAdvancedAnalytics(Authentication authentication) {
        User user = requireUser(authentication);
        if (!hasAdvancedAnalytics(user)) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "Advanced analytics requires a PRO or ENTERPRISE subscription");
        }
    }

    /** Generic minimum-tier check (FREE &lt; STARTER &lt; PRO &lt; ENTERPRISE). */
    public void requireTier(Authentication authentication, SubscriptionTier minimum) {
        User user = requireUser(authentication);
        if (getEffectiveTier(user).ordinal() < minimum.ordinal()) {
            throw new ResponseStatusException(HttpStatus.PAYMENT_REQUIRED,
                    "This feature requires a " + minimum + " subscription or higher");
        }
    }

    public boolean hasAiValuation(User user) {
        Optional<SubscriptionPlan> plan = activePlan(user);
        if (plan.isPresent()) {
            return Boolean.TRUE.equals(plan.get().getAiValuation());
        }
        SubscriptionTier tier = getEffectiveTier(user);
        return tier == SubscriptionTier.PRO || tier == SubscriptionTier.ENTERPRISE;
    }

    public boolean hasAdvancedAnalytics(User user) {
        Optional<SubscriptionPlan> plan = activePlan(user);
        if (plan.isPresent()) {
            return Boolean.TRUE.equals(plan.get().getAdvancedAnalytics());
        }
        SubscriptionTier tier = getEffectiveTier(user);
        return tier == SubscriptionTier.PRO || tier == SubscriptionTier.ENTERPRISE;
    }

    /**
     * Effective tier: the active subscription's plan tier when one exists
     * (ACTIVE or TRIALING); otherwise the tier stored on the user by the
     * Stripe webhook handlers; FREE when neither says otherwise. A
     * past-due / cancelled subscription row does not count as active, so a
     * lapsed payer falls back to the stored tier — which the
     * subscription-deleted handler resets to FREE.
     */
    public SubscriptionTier getEffectiveTier(User user) {
        Optional<UserSubscription> active = stripeService.getActiveSubscription(user.getId());
        if (active.isPresent() && active.get().getPlan() != null) {
            return active.get().getPlan().getTier();
        }
        return parseTier(user.getSubscriptionTier());
    }

    private Optional<SubscriptionPlan> activePlan(User user) {
        return stripeService.getActiveSubscription(user.getId())
                .map(UserSubscription::getPlan);
    }

    private User requireUser(Authentication authentication) {
        if (authentication == null || authentication.getName() == null) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "User not found"));
    }

    private SubscriptionTier parseTier(String tier) {
        if (tier == null || tier.isBlank()) {
            return SubscriptionTier.FREE;
        }
        try {
            return SubscriptionTier.valueOf(tier.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return SubscriptionTier.FREE;
        }
    }
}
