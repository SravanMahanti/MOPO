package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.GeminiConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Gemini {@code embedContent} implementation of {@link EmbeddingProvider}.
 *
 * <p>Disabled by default ({@code mopo.ai.embeddings.enabled=false}): while
 * disabled, {@link #isAvailable()} is false, no API call is ever made (no
 * spend), and catalog retrieval uses the keyword fallback. Enabling requires
 * the flag plus a configured Gemini API key. Output dimensionality is pinned
 * to 768 to match the pgvector column added in V46.
 *
 * <p>Only ever called by {@link CatalogContextService} with licensed text
 * (CC0/user contextText or the user's own query/mood text) — see the
 * licensing rule on {@link EmbeddingProvider}.
 *
 * <p>NOTE: not yet exercised against the live Gemini API (flag off, no spend
 * authorized for bulk generation). Verify model name / response shape with a
 * single dry-run call before enabling the backfill job.
 */
@Service
public class GeminiEmbeddingProvider implements EmbeddingProvider {

    private static final Logger log = LoggerFactory.getLogger(GeminiEmbeddingProvider.class);

    private final GeminiConfig geminiConfig;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    @Value("${mopo.ai.embeddings.enabled:false}")
    private boolean embeddingsEnabled;

    @Value("${mopo.ai.embeddings.model:gemini-embedding-001}")
    private String embeddingModel;

    @Value("${mopo.ai.embeddings.dimension:768}")
    private int dimension;

    public GeminiEmbeddingProvider(GeminiConfig geminiConfig,
                                   @Qualifier("geminiRestTemplate") RestTemplate restTemplate,
                                   ObjectMapper objectMapper) {
        this.geminiConfig = geminiConfig;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    @Override
    public String model() {
        return embeddingModel;
    }

    @Override
    public int dimension() {
        return dimension;
    }

    @Override
    public boolean isAvailable() {
        return embeddingsEnabled && geminiConfig.isConfigured();
    }

    @Override
    public Optional<float[]> embed(String text) {
        if (!isAvailable() || text == null || text.isBlank()) {
            return Optional.empty();
        }
        try {
            HttpHeaders headers = new HttpHeaders();
            headers.setContentType(MediaType.APPLICATION_JSON);

            Map<String, Object> requestBody = Map.of(
                    "model", "models/" + embeddingModel,
                    "content", Map.of("parts", List.of(Map.of("text", text))),
                    "outputDimensionality", dimension
            );

            String url = String.format("%s/models/%s:embedContent?key=%s",
                    geminiConfig.getApiUrl(), embeddingModel, geminiConfig.getApiKey());

            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.POST, new HttpEntity<>(requestBody, headers), String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                log.warn("Gemini embedContent returned {}", response.getStatusCode());
                return Optional.empty();
            }
            JsonNode values = objectMapper.readTree(response.getBody())
                    .path("embedding").path("values");
            if (!values.isArray() || values.isEmpty()) {
                log.warn("Gemini embedContent response had no embedding values");
                return Optional.empty();
            }
            float[] vector = new float[values.size()];
            for (int i = 0; i < values.size(); i++) {
                vector[i] = (float) values.get(i).asDouble();
            }
            if (vector.length != dimension) {
                log.warn("Embedding dimension {} != configured {}; refusing to store/query",
                        vector.length, dimension);
                return Optional.empty();
            }
            return Optional.of(vector);
        } catch (Exception e) {
            log.warn("Gemini embedding call failed: {}", e.getMessage());
            return Optional.empty();
        }
    }
}
