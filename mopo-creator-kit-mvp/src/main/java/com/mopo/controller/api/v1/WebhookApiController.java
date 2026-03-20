package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.service.StripeService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

/**
 * REST API endpoint for handling third-party webhook events.
 * Currently supports Stripe webhook integration for subscription management.
 */
@RestController
@RequestMapping("/api/v1/webhooks")
@Tag(name = "Webhooks", description = "Third-party webhook handlers (Stripe, etc.)")
public class WebhookApiController {

    private static final Logger log = LoggerFactory.getLogger(WebhookApiController.class);

    private final StripeService stripeService;

    public WebhookApiController(StripeService stripeService) {
        this.stripeService = stripeService;
    }

    /**
     * Handle Stripe webhook events.
     * Validates webhook signature and processes events including:
     * - checkout.session.completed: Creates user subscription
     * - customer.subscription.updated: Updates subscription details and billing period
     * - customer.subscription.deleted: Cancels subscription and downgrades user
     * - invoice.payment_failed: Marks subscription as past due
     *
     * @param payload Raw webhook payload from Stripe
     * @param sigHeader Stripe webhook signature header (required for verification)
     * @return Success response if webhook is processed, error if validation fails
     */
    @PostMapping("/stripe")
    @Operation(summary = "Handle Stripe webhook events",
            description = "Processes Stripe subscription events: checkout.session.completed, customer.subscription.updated, " +
                    "customer.subscription.deleted, invoice.payment_failed. Signature verification required.")
    public ResponseEntity<ApiResponse<String>> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String sigHeader) {
        try {
            if (sigHeader == null || sigHeader.isBlank()) {
                log.warn("Stripe webhook received without signature header");
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("INVALID_SIGNATURE", "Missing Stripe-Signature header"));
            }

            stripeService.handleWebhookEvent(payload, sigHeader);
            log.info("Successfully processed Stripe webhook event");
            return ResponseEntity.ok(ApiResponse.ok("OK", "Webhook processed successfully"));

        } catch (IllegalArgumentException e) {
            log.warn("Stripe webhook validation failed: {}", e.getMessage());
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("INVALID_SIGNATURE", e.getMessage()));
        } catch (Exception e) {
            log.error("Error processing Stripe webhook: {}", e.getMessage(), e);
            return ResponseEntity.status(500)
                    .body(ApiResponse.error("WEBHOOK_ERROR", e.getMessage()));
        }
    }
}
