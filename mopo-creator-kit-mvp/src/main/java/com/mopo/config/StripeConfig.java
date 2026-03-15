package com.mopo.config;

import com.stripe.Stripe;
import jakarta.annotation.PostConstruct;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;

@Configuration
public class StripeConfig {

    @Value("${stripe.api-key:}")
    private String apiKey;

    @Value("${stripe.webhook-secret:}")
    private String webhookSecret;

    @Value("${stripe.publishable-key:}")
    private String publishableKey;

    @Value("${stripe.enabled:false}")
    private boolean enabled;

    @Value("${stripe.success-url:http://localhost:8081/b2b/billing?success=true}")
    private String successUrl;

    @Value("${stripe.cancel-url:http://localhost:8081/b2b/billing?cancelled=true}")
    private String cancelUrl;

    @PostConstruct
    public void init() {
        if (enabled && apiKey != null && !apiKey.isBlank()) {
            Stripe.apiKey = apiKey;
        }
    }

    public String getWebhookSecret() { return webhookSecret; }
    public String getPublishableKey() { return publishableKey; }
    public boolean isEnabled() { return enabled; }
    public String getSuccessUrl() { return successUrl; }
    public String getCancelUrl() { return cancelUrl; }
}
