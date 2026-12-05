package com.mopo.service;

import com.mopo.config.AiTierConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Provides unified AI provider abstraction with 3-tier fallback strategy.
 * CHEAP tier: Gemini 3.8 Flash (free tier, ~$0.75/M input tokens)
 * MEDIUM tier: Gemini 3.8 Flash (balanced cost/quality)
 * EXPENSIVE tier: Claude Sonnet (highest quality)
 *
 * Each tier can be configured independently to use different providers/models.
 * Fallback chain: Configured tier → cheaper tier → heuristic fallback.
 */
@Service
public class AiProviderService {

    private static final Logger log = LoggerFactory.getLogger(AiProviderService.class);

    public enum AiTier {
        CHEAP, MEDIUM, EXPENSIVE
    }

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ClaudeService claudeService;

    @Autowired
    private AiTierConfig aiTierConfig;

    @Value("${mopo.ai.primary-provider:gemini}")
    private String primaryProvider;

    @Value("${mopo.ai.fallback-provider:claude}")
    private String fallbackProvider;

    /**
     * Send a message using the specified tier with intelligent fallback.
     * Falls back to cheaper tiers if the configured provider fails.
     *
     * @param systemPrompt The system/context prompt
     * @param userMessage The user message
     * @param tier The cost tier to use
     * @return Optional containing the response, or empty if all providers fail
     */
    public Optional<String> sendMessage(String systemPrompt, String userMessage, AiTier tier) {
        Optional<String> response = sendMessageToTier(systemPrompt, userMessage, tier);

        if (response.isEmpty()) {
            response = sendMessageWithFallback(systemPrompt, userMessage, tier);
        }

        return response;
    }

    /**
     * Send a message using the default tier (configured in mopo.ai.default-tier).
     * This preserves backward compatibility with existing code.
     *
     * @param systemPrompt The system/context prompt
     * @param userMessage The user message
     * @return Optional containing the response, or empty if all providers fail
     */
    public Optional<String> sendMessage(String systemPrompt, String userMessage) {
        String defaultTierStr = aiTierConfig.getDefaultTier();
        AiTier tier = AiTier.valueOf(defaultTierStr.toUpperCase());
        return sendMessage(systemPrompt, userMessage, tier);
    }

    /**
     * Convenience method for CHEAP tier.
     */
    public Optional<String> sendMessageCheap(String systemPrompt, String userMessage) {
        return sendMessage(systemPrompt, userMessage, AiTier.CHEAP);
    }

    /**
     * Convenience method for MEDIUM tier.
     */
    public Optional<String> sendMessageMedium(String systemPrompt, String userMessage) {
        return sendMessage(systemPrompt, userMessage, AiTier.MEDIUM);
    }

    /**
     * Convenience method for EXPENSIVE tier.
     */
    public Optional<String> sendMessageExpensive(String systemPrompt, String userMessage) {
        return sendMessage(systemPrompt, userMessage, AiTier.EXPENSIVE);
    }

    /**
     * Try to send the message to the configured provider for the given tier.
     */
    private Optional<String> sendMessageToTier(String systemPrompt, String userMessage, AiTier tier) {
        try {
            AiTierConfig.TierConfig tierConfig = aiTierConfig.getTierConfig(tier.name());
            String provider = tierConfig.getProvider();

            if ("gemini".equalsIgnoreCase(provider)) {
                Optional<String> response = geminiService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Gemini for {} tier", tier);
                    return response;
                }
            } else if ("claude".equalsIgnoreCase(provider)) {
                Optional<String> response = claudeService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Claude for {} tier", tier);
                    return response;
                }
            }
        } catch (Exception e) {
            log.warn("{} tier provider failed: {}", tier, e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Fallback strategy: try cheaper tiers, then heuristic.
     * EXPENSIVE → try MEDIUM → try CHEAP → heuristic
     * MEDIUM → try CHEAP → heuristic
     * CHEAP → heuristic
     */
    private Optional<String> sendMessageWithFallback(String systemPrompt, String userMessage, AiTier requestedTier) {
        if (requestedTier == AiTier.EXPENSIVE) {
            Optional<String> response = sendMessageToTier(systemPrompt, userMessage, AiTier.MEDIUM);
            if (response.isPresent()) return response;
        }

        if (requestedTier != AiTier.CHEAP) {
            Optional<String> response = sendMessageToTier(systemPrompt, userMessage, AiTier.CHEAP);
            if (response.isPresent()) return response;
        }

        log.warn("All AI providers unavailable for {} tier; using heuristic fallback", requestedTier);
        return Optional.empty();
    }

    /**
     * Check if any AI provider is configured.
     */
    public boolean isAnyProviderConfigured() {
        return geminiService.isConfigured() || claudeService.isConfigured();
    }
}
