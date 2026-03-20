package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.ClaudeConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class ClaudeService {

    private static final Logger log = LoggerFactory.getLogger(ClaudeService.class);

    @Autowired
    private ClaudeConfig claudeConfig;

    @Autowired
    private RestTemplate claudeRestTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    public boolean isConfigured() {
        return claudeConfig != null && claudeConfig.isConfigured();
    }

    /**
     * Send a prompt to the Claude API and return the text response.
     * Returns empty if Claude is not configured or the call fails.
     */
    public Optional<String> sendMessage(String systemPrompt, String userMessage) {
        if (!claudeConfig.isConfigured()) {
            log.debug("Claude API is not configured; skipping AI call");
            return Optional.empty();
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);
            headers.set("x-api-key", claudeConfig.getApiKey());
            headers.set("anthropic-version", claudeConfig.getApiVersion());

            Map<String, Object> requestBody = Map.of(
                    "model", claudeConfig.getModel(),
                    "max_tokens", claudeConfig.getMaxTokens(),
                    "system", systemPrompt,
                    "messages", List.of(
                            Map.of("role", "user", "content", userMessage)
                    )
            );

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            ResponseEntity<String> response = claudeRestTemplate.exchange(
                    claudeConfig.getApiUrl(),
                    HttpMethod.POST,
                    entity,
                    String.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode root = objectMapper.readTree(response.getBody());
                JsonNode contentArray = root.path("content");
                if (contentArray.isArray() && !contentArray.isEmpty()) {
                    String text = contentArray.get(0).path("text").asText("");
                    if (!text.isEmpty()) {
                        return Optional.of(text);
                    }
                }
                log.warn("Claude response had no extractable text content");
            }

        } catch (RestClientException e) {
            log.error("Claude API call failed: {}", e.getMessage());
        } catch (Exception e) {
            log.error("Error processing Claude response: {}", e.getMessage());
        }

        return Optional.empty();
    }
}
