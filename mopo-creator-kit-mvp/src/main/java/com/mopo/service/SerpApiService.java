package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.SerpApiConfig;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Searches the web via SerpAPI (Google search) to discover potential piracy
 * sources for a given movie title. Returns structured search results that can
 * be fed into the AI classification pipeline.
 *
 * <p>When SerpAPI is not configured the service returns an empty list and callers
 * should fall back to simulated detection.
 */
@Service
public class SerpApiService {

    private static final Logger log = LoggerFactory.getLogger(SerpApiService.class);

    private static final String[] PIRACY_SEARCH_SUFFIXES = {
        "free download",
        "torrent",
        "watch online free",
        "full movie download HD",
        "leaked cam print"
    };

    private final SerpApiConfig config;
    private final RestTemplate restTemplate;
    private final ObjectMapper objectMapper;

    public SerpApiService(SerpApiConfig config, RestTemplate restTemplate, ObjectMapper objectMapper) {
        this.config = config;
        this.restTemplate = restTemplate;
        this.objectMapper = objectMapper;
    }

    public boolean isConfigured() {
        return config.isConfigured();
    }

    /**
     * Run multiple piracy-oriented Google searches for the given movie title.
     * Each search appends a different piracy keyword suffix.
     *
     * @param movieTitle          the movie's name
     * @param additionalQuery     optional extra terms (may be null)
     * @return deduplicated list of organic search results
     */
    public List<SearchResult> searchForPiracy(String movieTitle, String additionalQuery) {
        return searchForPiracy(movieTitle, additionalQuery, PIRACY_SEARCH_SUFFIXES);
    }

    /**
     * Same as {@link #searchForPiracy(String, String)} but with a caller-chosen
     * set of keyword suffixes — used by PiracyWatch, which searches the title
     * plus leak keywords ("watch online", "download", "Telegram", "HD print").
     */
    public List<SearchResult> searchForPiracy(String movieTitle, String additionalQuery, String[] suffixes) {
        if (!config.isConfigured()) {
            log.debug("SerpAPI not configured; skipping web search");
            return Collections.emptyList();
        }

        List<SearchResult> allResults = new ArrayList<>();

        for (String suffix : suffixes) {
            String query = movieTitle + " " + suffix;
            if (additionalQuery != null && !additionalQuery.isBlank()) {
                query += " " + additionalQuery;
            }

            try {
                List<SearchResult> results = executeSearch(query);
                allResults.addAll(results);
            } catch (Exception e) {
                log.warn("SerpAPI search failed for query '{}': {}", query, e.getMessage());
            }
        }

        return deduplicateByUrl(allResults);
    }

    private List<SearchResult> executeSearch(String query) {
        URI uri = UriComponentsBuilder.fromHttpUrl(config.getBaseUrl())
                .queryParam("q", query)
                .queryParam("api_key", config.getApiKey())
                .queryParam("engine", "google")
                .queryParam("num", 10)
                .build()
                .toUri();

        log.debug("SerpAPI request: {}", query);

        String json;
        try {
            json = restTemplate.getForObject(uri, String.class);
        } catch (RestClientException e) {
            log.error("SerpAPI HTTP error: {}", e.getMessage());
            return Collections.emptyList();
        }

        return parseOrganicResults(json, query);
    }

    private List<SearchResult> parseOrganicResults(String json, String query) {
        List<SearchResult> results = new ArrayList<>();
        if (json == null) return results;

        try {
            JsonNode root = objectMapper.readTree(json);
            JsonNode organic = root.path("organic_results");

            if (!organic.isArray()) return results;

            for (JsonNode item : organic) {
                SearchResult sr = new SearchResult();
                sr.setSearchQuery(query);
                sr.setTitle(item.path("title").asText(""));
                sr.setLink(item.path("link").asText(""));
                sr.setSnippet(item.path("snippet").asText(""));
                sr.setDisplayedLink(item.path("displayed_link").asText(""));
                sr.setPosition(item.path("position").asInt(0));

                if (!sr.getLink().isBlank()) {
                    results.add(sr);
                }
            }
        } catch (Exception e) {
            log.error("Failed to parse SerpAPI response: {}", e.getMessage());
        }

        return results;
    }

    private List<SearchResult> deduplicateByUrl(List<SearchResult> results) {
        List<SearchResult> unique = new ArrayList<>();
        java.util.Set<String> seenUrls = new java.util.HashSet<>();

        for (SearchResult sr : results) {
            String normalized = sr.getLink().toLowerCase().replaceAll("/$", "");
            if (seenUrls.add(normalized)) {
                unique.add(sr);
            }
        }
        return unique;
    }

    /**
     * A single organic search result from SerpAPI.
     */
    public static class SearchResult {
        private String searchQuery;
        private String title;
        private String link;
        private String snippet;
        private String displayedLink;
        private int position;

        public String getSearchQuery() { return searchQuery; }
        public void setSearchQuery(String searchQuery) { this.searchQuery = searchQuery; }

        public String getTitle() { return title; }
        public void setTitle(String title) { this.title = title; }

        public String getLink() { return link; }
        public void setLink(String link) { this.link = link; }

        public String getSnippet() { return snippet; }
        public void setSnippet(String snippet) { this.snippet = snippet; }

        public String getDisplayedLink() { return displayedLink; }
        public void setDisplayedLink(String displayedLink) { this.displayedLink = displayedLink; }

        public int getPosition() { return position; }
        public void setPosition(int position) { this.position = position; }

        /**
         * Extracts the domain name from the link URL.
         */
        public String extractDomain() {
            try {
                java.net.URI uri = java.net.URI.create(link);
                String host = uri.getHost();
                return host != null ? host.replaceFirst("^www\\.", "") : (displayedLink != null ? displayedLink : "");
            } catch (Exception e) {
                return displayedLink != null ? displayedLink : "";
            }
        }
    }
}
