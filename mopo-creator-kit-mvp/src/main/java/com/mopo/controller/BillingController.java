package com.mopo.controller;

import com.mopo.config.StripeConfig;
import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.User;
import com.mopo.entity.UserSubscription;
import com.mopo.service.StripeService;
import com.mopo.service.TenantService;
import com.stripe.exception.StripeException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;

@Controller
@RequestMapping("/b2b/billing")
public class BillingController {

    private static final Logger log = LoggerFactory.getLogger(BillingController.class);

    private final StripeService stripeService;
    private final StripeConfig stripeConfig;
    private final TenantService tenantService;

    public BillingController(StripeService stripeService, StripeConfig stripeConfig, TenantService tenantService) {
        this.stripeService = stripeService;
        this.stripeConfig = stripeConfig;
        this.tenantService = tenantService;
    }

    @GetMapping
    public String billingPage(Authentication authentication, Model model) {
        User user = tenantService.resolveUser(authentication);
        model.addAttribute("user", user);
        model.addAttribute("stripeEnabled", stripeConfig.isEnabled());
        model.addAttribute("publishableKey", stripeConfig.getPublishableKey());

        List<SubscriptionPlan> plans = stripeService.getAvailablePlans();
        model.addAttribute("plans", plans);

        Optional<UserSubscription> activeSub = stripeService.getActiveSubscription(user.getId());
        model.addAttribute("currentSubscription", activeSub.orElse(null));
        model.addAttribute("currentTier", user.getSubscriptionTier() != null ? user.getSubscriptionTier() : "FREE");

        return "b2b/billing";
    }

    @PostMapping("/subscribe")
    public String subscribe(@RequestParam Long planId, Authentication authentication,
                            RedirectAttributes redirectAttributes) {
        User user = tenantService.resolveUser(authentication);

        if (!stripeConfig.isEnabled()) {
            redirectAttributes.addFlashAttribute("error",
                    "Billing is not yet configured. Please contact support.");
            return "redirect:/b2b/billing";
        }

        try {
            SubscriptionPlan plan = stripeService.getAvailablePlans().stream()
                    .filter(p -> p.getId().equals(planId))
                    .findFirst()
                    .orElseThrow(() -> new IllegalArgumentException("Invalid plan"));

            if (plan.getStripePriceId() == null || plan.getStripePriceId().isBlank()) {
                redirectAttributes.addFlashAttribute("error",
                        "This plan is not yet available for purchase. Please contact support.");
                return "redirect:/b2b/billing";
            }

            String checkoutUrl = stripeService.createCheckoutSession(user, plan);
            return "redirect:" + checkoutUrl;
        } catch (StripeException e) {
            log.error("Stripe checkout error for user {}", user.getEmail(), e);
            redirectAttributes.addFlashAttribute("error",
                    "Payment processing error. Please try again later.");
            return "redirect:/b2b/billing";
        }
    }
}
