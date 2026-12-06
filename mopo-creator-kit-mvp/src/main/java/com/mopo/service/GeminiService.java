package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.GeminiConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.*;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class GeminiService {

    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);

    @Autowired
    private GeminiConfig geminiConfig;

    @Autowired
    @Qualifier("geminiRestTemplate")
    private RestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Send a prompt to the Google Gemini API and return the text response.
     * Returns empty if Gemini is not configured or the call fails.
     */
    public Optional<String> sendMessage(String systemPrompt, String userMessage) {
        if (!geminiConfig.isConfigured()) {
            log.debug("Gemini API is not configured; skipping AI call");
            return Optional.empty();
        }

        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> systemInstruction = Map.of(
                    "parts", List.of(Map.of("text", systemPrompt))
            );

            Map<String, Object> requestBody = Map.of(
                    "contents", List.of(
                            Map.of("parts", List.of(Map.of("text", userMessage)))
                    ),
                    "systemInstruction", systemInstruction
            );

            HttpEntity<Map<String, Object>> entity = new HttpEntity<>(requestBody, headers);

            String url = String.format(
                    "%s/models/%s:generateContent?key=%s",
                    geminiConfig.getApiUrl(),
                    geminiConfig.getModel(),
                    geminiConfig.getApiKey()
            );

            ResponseEntity<String> response = restTemplate.exchange(
                    url,
                    HttpMethod.POST,
                    entity,
                    String.class
            );

            if (response.getStatusCode().is2xxSuccessful() && response.getBody() != null) {
                JsonNode root = objectMapper.readTree(response.getBody());
                JsonNode candidates = root.path("candidates");
                if (candidates.isArray() && !candidates.isEmpty()) {
                    JsonNode content = candidates.get(0).path("content");
                    JsonNode parts = content.path("parts");
                    if (parts.isArray() && !parts.isEmpty()) {
                        String text = parts.get(0).path("text").asText("");
                        if (!text.isEmpty()) {
                            return Optional.of(text);
                        }
                    }
                }
                log.warn("Gemini response had no extractable text content");
            }

        } catch (RestClientException e) {
            log.error("Gemini API call failed: {}", e.getMessage());
        } catch (Exception e) {
            log.error("Error processing Gemini response: {}", e.getMessage());
        }

        return Optional.empty();
    }

    /**
     * Check if Gemini is configured and available.
     */
    public boolean isConfigured() {
        return geminiConfig.isConfigured();
    }
}
