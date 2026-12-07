package com.mopo.controller.api.v1;

import com.mopo.config.StripeConfig;
import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.User;
import com.mopo.entity.UserSubscription;
import com.mopo.repository.UserRepository;
import com.mopo.service.StripeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.*;

@RestController
@RequestMapping("/api/v1/billing")
@Tag(name = "Billing", description = "Subscription and billing management")
public class BillingApiController {

    private final StripeService stripeService;
    private final UserRepository userRepository;
    private final StripeConfig stripeConfig;

    public BillingApiController(StripeService stripeService, UserRepository userRepository,
                                StripeConfig stripeConfig) {
        this.stripeService = stripeService;
        this.userRepository = userRepository;
        this.stripeConfig = stripeConfig;
    }

    @GetMapping("/subscription")
    @Operation(summary = "Get current subscription status and available plans")
    public ResponseEntity<ApiResponse<Map<String, Object>>> getSubscription(Authentication authentication) {
        try {
            Map<String, Object> result = new LinkedHashMap<>();

            List<SubscriptionPlan> plans = stripeService.getAvailablePlans();
            List<Map<String, Object>> planList = plans.stream().map(p -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", p.getId());
                m.put("name", p.getName());
                m.put("tier", p.getTier().name());
                m.put("description", p.getDescription());
                m.put("price", p.getMonthlyPriceUsd());
                // BU-8: the page must not offer an "Upgrade Now" button for
                // a plan that cannot be bought. A plan is purchasable only
                // when it has a Stripe price id AND Stripe is enabled; the
                // live instance currently has neither, so every paid plan
                // reports available=false until Stripe is configured.
                // Round 4: name the actual blocker. Stripe being disabled
                // is the root cause (no price id can exist without it), so
                // it is reported first — the old order hid it behind the
                // generic "not yet available" text and the page never said
                // Stripe was the reason.
                boolean hasPriceId = p.getStripePriceId() != null && !p.getStripePriceId().isBlank();
                boolean available = hasPriceId && stripeConfig.isEnabled();
                m.put("available", available);
                m.put("unavailableReason", available ? null
                        : !stripeConfig.isEnabled() ? "Paid plans are not available yet — Stripe payments are not set up"
                        : "This plan is not yet available for purchase");
                return m;
            }).toList();
            result.put("plans", planList);

            if (authentication != null) {
                User user = userRepository.findByEmail(authentication.getName()).orElse(null);
                if (user != null) {
                    result.put("currentTier", user.getSubscriptionTier() != null ? user.getSubscriptionTier() : "FREE");
                    Optional<UserSubscription> activeSub = stripeService.getActiveSubscription(user.getId());
                    result.put("hasActiveSubscription", activeSub.isPresent());
                }
            } else {
                result.put("currentTier", "FREE");
                result.put("hasActiveSubscription", false);
            }

            return ResponseEntity.ok(ApiResponse.ok(result));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get subscription info: " + e.getMessage()));
        }
    }

    @PostMapping("/upgrade")
    @Operation(summary = "Start a Stripe checkout for a plan upgrade")
    public ResponseEntity<ApiResponse<Map<String, Object>>> upgradePlan(
            @RequestBody UpgradeRequest request,
            Authentication authentication) {
        try {
            if (authentication == null || authentication.getName() == null) {
                return ResponseEntity.status(401).body(ApiResponse.error("Authentication required"));
            }
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }
            if (request == null || request.getPlanId() == null || request.getPlanId().isBlank()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("planId is required"));
            }
            // The Next.js billing page sends tier slugs ("free" / "starter" /
            // "pro" / "enterprise"), not DB ids. The Free plan needs no
            // checkout at all.
            if ("free".equalsIgnoreCase(request.getPlanId().trim())) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("The Free plan requires no checkout"));
            }
            SubscriptionPlan plan = stripeService.getAvailablePlans().stream()
                    .filter(p -> p.getTier() != null
                            && p.getTier().name().equalsIgnoreCase(request.getPlanId().trim()))
                    .findFirst()
                    .orElse(null);
            if (plan == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Unknown plan: " + request.getPlanId()));
            }
            if (plan.getStripePriceId() == null || plan.getStripePriceId().isBlank()) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("This plan is not yet available for purchase"));
            }
            String checkoutUrl;
            try {
                checkoutUrl = stripeService.createCheckoutSession(user, plan);
            } catch (IllegalStateException e) {
                // Stripe not enabled — same message the Thymeleaf billing
                // page showed; the frontend surfaces it instead of a 500.
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("Billing is not yet configured. Please contact support."));
            }
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("checkoutUrl", checkoutUrl);
            data.put("planId", plan.getTier().name());
            return ResponseEntity.ok(ApiResponse.ok(data, "Checkout session created."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to start checkout: " + e.getMessage()));
        }
    }

    /**
     * JSON body for POST /api/v1/billing/upgrade (Phase 2, WS3). New
     * endpoint: the Next.js billing page already called it, but it did
     * not exist — the only subscribe path was the Thymeleaf form POST.
     * planId is the tier slug the page sends ("starter" / "pro" /
     * "enterprise"); the response carries the Stripe checkout URL for
     * the page to redirect to.
     */
    public static class UpgradeRequest {
        private String planId;

        public String getPlanId() { return planId; }
        public void setPlanId(String planId) { this.planId = planId; }
    }
}
