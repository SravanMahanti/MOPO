package com.mopo.controller;

import com.mopo.config.StripeConfig;
import com.mopo.service.StripeService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/webhooks")
public class WebhookController {

    // NOTE (Phase 1): this is the ONLY Stripe webhook endpoint. The duplicate
    // /api/v1/webhooks/stripe controller was removed: the API security chain
    // requires JWT authentication for /api/**, which Stripe cannot present,
    // so that endpoint was unreachable. Stripe must be configured with this
    // URL: POST /webhooks/stripe. Signature verification happens inside
    // StripeService.handleWebhookEvent — there is no unverified handler.

    private static final Logger log = LoggerFactory.getLogger(WebhookController.class);

    private final StripeService stripeService;
    private final StripeConfig stripeConfig;

    public WebhookController(StripeService stripeService, StripeConfig stripeConfig) {
        this.stripeService = stripeService;
        this.stripeConfig = stripeConfig;
    }

    @PostMapping("/stripe")
    public ResponseEntity<String> handleStripeWebhook(
            @RequestBody String payload,
            @RequestHeader("Stripe-Signature") String sigHeader) {

        if (!stripeConfig.isEnabled()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body("Stripe not enabled");
        }

        try {
            stripeService.handleWebhookEvent(payload, sigHeader);
            return ResponseEntity.ok("OK");
        } catch (IllegalArgumentException e) {
            log.error("Invalid Stripe webhook: {}", e.getMessage());
            return ResponseEntity.badRequest().body(e.getMessage());
        } catch (Exception e) {
            log.error("Error processing Stripe webhook", e);
            return ResponseEntity.status(HttpStatus.INTERNAL_SERVER_ERROR)
                    .body("Internal error");
        }
    }
}
