package com.mopo.buzz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;

/**
 * GDELT DOC 2.0 news strip: free, no key, ~3-month window, URL/title/
 * domain/date/tone only (no article body — link out, never republish).
 * Best-effort reliability: failures return an empty strip with a status,
 * never an exception into the dashboard. Polite rate limit: at most one
 * request per 5 seconds across the whole app (research politeness limit).
 */
@Component
public class GdeltNewsClient {

    private static final Logger log = LoggerFactory.getLogger(GdeltNewsClient.class);
    private static final long MIN_INTERVAL_MS = 5_000;

    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;
    private long lastCallAtMs;

    public GdeltNewsClient(RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public record NewsItem(String title, String url, String domain, String seenDate, Double tone) {
    }

    public record NewsStrip(String status, List<NewsItem> items) {
    }

    public synchronized NewsStrip fetchNews(String query, int maxRecords) {
        long wait = MIN_INTERVAL_MS - (System.currentTimeMillis() - lastCallAtMs);
        if (lastCallAtMs > 0 && wait > 0) {
            return new NewsStrip("RATE_LIMITED_POLITE", List.of());
        }
        lastCallAtMs = System.currentTimeMillis();
        String url = UriComponentsBuilder.fromHttpUrl("https://api.gdeltproject.org/api/v2/doc/doc")
                .queryParam("query", query)
                .queryParam("mode", "ArtList")
                .queryParam("format", "json")
                .queryParam("maxrecords", Math.min(50, Math.max(1, maxRecords)))
                .queryParam("sort", "DateDesc")
                .build().toUriString();
        try {
            String body = restTemplate.getForObject(url, String.class);
            if (body == null || body.isBlank()) return new NewsStrip("EMPTY", List.of());
            JsonNode root = objectMapper.readTree(body);
            List<NewsItem> items = new ArrayList<>();
            for (JsonNode a : root.path("articles")) {
                items.add(new NewsItem(a.path("title").asText(null), a.path("url").asText(null),
                        a.path("domain").asText(null), a.path("seendate").asText(null),
                        a.path("tone").isNumber() ? a.path("tone").asDouble() : null));
            }
            return new NewsStrip(items.isEmpty() ? "EMPTY" : "OK", items);
        } catch (Exception e) {
            log.warn("GDELT news fetch failed: {}", e.getMessage());
            return new NewsStrip("UNAVAILABLE", List.of());
        }
    }
}
