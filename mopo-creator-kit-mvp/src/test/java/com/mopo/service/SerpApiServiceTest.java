package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.config.SerpApiConfig;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class SerpApiServiceTest {

    private SerpApiConfig config;
    private RestTemplate restTemplate;
    private SerpApiService service;

    @BeforeEach
    void setUp() {
        config = new SerpApiConfig();
        restTemplate = mock(RestTemplate.class);
        service = new SerpApiService(config, restTemplate, new ObjectMapper());
    }

    @Test
    void testIsConfiguredReturnsFalseWhenDisabled() {
        config.setEnabled(false);
        config.setApiKey("some-key");
        assertFalse(service.isConfigured());
    }

    @Test
    void testIsConfiguredReturnsFalseWhenNoKey() {
        config.setEnabled(true);
        config.setApiKey("");
        assertFalse(service.isConfigured());
    }

    @Test
    void testIsConfiguredReturnsTrueWhenEnabledWithKey() {
        config.setEnabled(true);
        config.setApiKey("valid-api-key");
        assertTrue(service.isConfigured());
    }

    @Test
    void testSearchReturnsEmptyWhenNotConfigured() {
        config.setEnabled(false);
        List<SerpApiService.SearchResult> results = service.searchForPiracy("Pushpa 2", null);
        assertTrue(results.isEmpty());
        verifyNoInteractions(restTemplate);
    }

    @Test
    void testSearchParsesOrganicResults() {
        config.setEnabled(true);
        config.setApiKey("test-key");
        config.setBaseUrl("https://serpapi.com/search.json");

        String fakeResponse = """
            {
              "organic_results": [
                {
                  "position": 1,
                  "title": "Pushpa 2 Full Movie Download HD",
                  "link": "https://1337x.to/pushpa-2-download",
                  "snippet": "Download Pushpa 2 torrent...",
                  "displayed_link": "1337x.to"
                },
                {
                  "position": 2,
                  "title": "Pushpa 2 Watch Online Free",
                  "link": "https://fmovies.to/pushpa-2",
                  "snippet": "Watch Pushpa 2 free streaming...",
                  "displayed_link": "fmovies.to"
                }
              ]
            }
            """;

        when(restTemplate.getForObject(any(java.net.URI.class), eq(String.class)))
            .thenReturn(fakeResponse);

        List<SerpApiService.SearchResult> results = service.searchForPiracy("Pushpa 2", null);

        assertFalse(results.isEmpty());

        SerpApiService.SearchResult first = results.stream()
            .filter(r -> r.getLink().contains("1337x"))
            .findFirst()
            .orElse(null);

        assertNotNull(first);
        assertEquals("Pushpa 2 Full Movie Download HD", first.getTitle());
        assertEquals("https://1337x.to/pushpa-2-download", first.getLink());
        assertEquals("1337x.to", first.extractDomain());
    }

    @Test
    void testSearchDeduplicatesResults() {
        config.setEnabled(true);
        config.setApiKey("test-key");

        String response = """
            {
              "organic_results": [
                { "position": 1, "title": "Same Page", "link": "https://example.com/page", "snippet": "test", "displayed_link": "example.com" },
                { "position": 2, "title": "Same Page Again", "link": "https://example.com/page", "snippet": "test2", "displayed_link": "example.com" }
              ]
            }
            """;

        when(restTemplate.getForObject(any(java.net.URI.class), eq(String.class)))
            .thenReturn(response);

        List<SerpApiService.SearchResult> results = service.searchForPiracy("Test Movie", null);

        long uniqueLinks = results.stream()
            .map(SerpApiService.SearchResult::getLink)
            .distinct()
            .count();

        assertEquals(results.size(), uniqueLinks, "Should not have duplicate URLs");
    }

    @Test
    void testSearchHandlesApiError() {
        config.setEnabled(true);
        config.setApiKey("test-key");

        when(restTemplate.getForObject(any(java.net.URI.class), eq(String.class)))
            .thenThrow(new org.springframework.web.client.RestClientException("Connection refused"));

        List<SerpApiService.SearchResult> results = service.searchForPiracy("Test Movie", null);

        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    void testSearchHandlesEmptyResponse() {
        config.setEnabled(true);
        config.setApiKey("test-key");

        when(restTemplate.getForObject(any(java.net.URI.class), eq(String.class)))
            .thenReturn("{\"organic_results\": []}");

        List<SerpApiService.SearchResult> results = service.searchForPiracy("Test Movie", null);

        assertNotNull(results);
        assertTrue(results.isEmpty());
    }

    @Test
    void testExtractDomainFromUrl() {
        SerpApiService.SearchResult sr = new SerpApiService.SearchResult();
        sr.setLink("https://www.1337x.to/movie/download");
        assertEquals("1337x.to", sr.extractDomain());
    }

    @Test
    void testExtractDomainFallsBackToDisplayedLink() {
        SerpApiService.SearchResult sr = new SerpApiService.SearchResult();
        sr.setLink("not-a-valid-url");
        sr.setDisplayedLink("example.com");
        assertEquals("example.com", sr.extractDomain());
    }
}
