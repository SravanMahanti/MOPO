package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Provides unified AI provider abstraction with intelligent fallback strategy.
 * Primary provider: Gemini (cheapest, ~$0.075/M input tokens)
 * Fallback provider: Claude (if Gemini fails or not configured)
 * Final fallback: null (services use local heuristics)
 */
@Service
public class AiProviderService {

    private static final Logger log = LoggerFactory.getLogger(AiProviderService.class);

    @Autowired
    private GeminiService geminiService;

    @Autowired
    private ClaudeService claudeService;

    @Value("${mopo.ai.primary-provider:gemini}")
    private String primaryProvider;

    @Value("${mopo.ai.fallback-provider:claude}")
    private String fallbackProvider;

    /**
     * Send a message to the primary AI provider with fallback strategy.
     *
     * @param systemPrompt The system/context prompt
     * @param userMessage The user message
     * @return Optional containing the response, or empty if all providers fail
     */
    public Optional<String> sendMessage(String systemPrompt, String userMessage) {
        Optional<String> response = sendMessageToPrimaryProvider(systemPrompt, userMessage);

        if (response.isEmpty()) {
            response = sendMessageToFallbackProvider(systemPrompt, userMessage);
        }

        return response;
    }

    /**
     * Try the primary provider based on configuration.
     */
    private Optional<String> sendMessageToPrimaryProvider(String systemPrompt, String userMessage) {
        try {
            if ("gemini".equalsIgnoreCase(primaryProvider)) {
                Optional<String> response = geminiService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Gemini as primary provider");
                    return response;
                }
            } else if ("claude".equalsIgnoreCase(primaryProvider)) {
                Optional<String> response = claudeService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Claude as primary provider");
                    return response;
                }
            }
        } catch (Exception e) {
            log.warn("Primary provider ({}) failed: {}", primaryProvider, e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Try the fallback provider.
     */
    private Optional<String> sendMessageToFallbackProvider(String systemPrompt, String userMessage) {
        try {
            if ("gemini".equalsIgnoreCase(fallbackProvider)) {
                Optional<String> response = geminiService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Gemini as fallback provider");
                    return response;
                }
            } else if ("claude".equalsIgnoreCase(fallbackProvider)) {
                Optional<String> response = claudeService.sendMessage(systemPrompt, userMessage);
                if (response.isPresent()) {
                    log.debug("Successfully used Claude as fallback provider");
                    return response;
                }
            }
        } catch (Exception e) {
            log.warn("Fallback provider ({}) failed: {}", fallbackProvider, e.getMessage());
        }

        log.warn("All AI providers unavailable; using heuristic fallback");
        return Optional.empty();
    }

    /**
     * Check if any AI provider is configured.
     */
    public boolean isAnyProviderConfigured() {
        return geminiService.isConfigured() || claudeService.isConfigured();
    }
}
