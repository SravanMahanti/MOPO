package com.mopo.controller.api.v1;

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

    public BillingApiController(StripeService stripeService, UserRepository userRepository) {
        this.stripeService = stripeService;
        this.userRepository = userRepository;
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
}
