package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.dto.WatchProviderDto;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

import java.time.Instant;
import java.util.*;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class WatchProviderService {

    private static final Logger log = LoggerFactory.getLogger(WatchProviderService.class);
    private static final long CACHE_TTL_HOURS = 24;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private RestTemplate restTemplate;

    @Autowired
    private ObjectMapper objectMapper;

    @Value("${tmdb.api-key:}")
    private String tmdbApiKey;

    @Value("${tmdb.base-url:https://api.themoviedb.org/3}")
    private String tmdbBaseUrl;

    // Cache: key = "movieId-countryCode", value = CacheEntry
    private static class CacheEntry {
        List<WatchProviderDto> providers;
        Instant cachedAt;

        CacheEntry(List<WatchProviderDto> providers) {
            this.providers = providers;
            this.cachedAt = Instant.now();
        }

        boolean isExpired() {
            return Instant.now().isAfter(cachedAt.plusSeconds(CACHE_TTL_HOURS * 3600));
        }
    }

    private final Map<String, CacheEntry> cache = new ConcurrentHashMap<>();

    /**
     * Get watch providers for a movie by country code.
     * Results are cached for 24 hours.
     */
    public List<WatchProviderDto> getWatchProviders(Long movieId, String countryCode) {
        String cacheKey = movieId + "-" + countryCode;

        CacheEntry cached = cache.get(cacheKey);
        if (cached != null && !cached.isExpired()) {
            log.debug("Watch providers for movie {} in {} returned from cache", movieId, countryCode);
            return cached.providers;
        }

        Movie movie = movieRepository.findById(movieId).orElse(null);
        if (movie == null || movie.getTmdbId() == null) {
            log.warn("Movie {} not found or has no TMDB ID", movieId);
            return Collections.emptyList();
        }

        List<WatchProviderDto> providers = fetchFromTmdb(movie.getTmdbId(), countryCode);
        cache.put(cacheKey, new CacheEntry(providers));

        return providers;
    }

    /**
     * Fetch watch/providers data from TMDB API.
     */
    private List<WatchProviderDto> fetchFromTmdb(Integer tmdbId, String countryCode) {
        try {
            String url = String.format("%s/movie/%d/watch/providers?api_key=%s",
                    tmdbBaseUrl, tmdbId, tmdbApiKey);

            ResponseEntity<String> response = restTemplate.exchange(
                    url, HttpMethod.GET, null, String.class);

            if (!response.getStatusCode().is2xxSuccessful() || response.getBody() == null) {
                log.warn("TMDB watch/providers API returned non-2xx status for movie {}", tmdbId);
                return Collections.emptyList();
            }

            JsonNode root = objectMapper.readTree(response.getBody());
            JsonNode results = root.path("results");

            if (!results.has(countryCode)) {
                log.debug("No watch providers found for movie {} in country {}", tmdbId, countryCode);
                return Collections.emptyList();
            }

            JsonNode countryData = results.path(countryCode);
            List<WatchProviderDto> providers = new ArrayList<>();

            // Parse streaming providers
            JsonNode flatrate = countryData.path("flatrate");
            if (flatrate.isArray()) {
                for (JsonNode provider : flatrate) {
                    providers.add(parseProvider(provider, "STREAM"));
                }
            }

            // Parse rent providers
            JsonNode rent = countryData.path("rent");
            if (rent.isArray()) {
                for (JsonNode provider : rent) {
                    providers.add(parseProvider(provider, "RENT"));
                }
            }

            // Parse buy providers
            JsonNode buy = countryData.path("buy");
            if (buy.isArray()) {
                for (JsonNode provider : buy) {
                    providers.add(parseProvider(provider, "BUY"));
                }
            }

            log.debug("Found {} watch providers for movie {} in {}", providers.size(), tmdbId, countryCode);
            return providers;

        } catch (Exception e) {
            log.error("Failed to fetch watch providers from TMDB for movie {}: {}", tmdbId, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Parse a provider node from TMDB response into a DTO.
     */
    private WatchProviderDto parseProvider(JsonNode node, String type) {
        WatchProviderDto dto = new WatchProviderDto();
        dto.setProviderId(node.path("provider_id").asInt());
        dto.setProviderName(node.path("provider_name").asText());
        dto.setLogoUrl("https://image.tmdb.org/t/p/original" + node.path("logo_path").asText());
        dto.setType(type);
        return dto;
    }

    /**
     * Get watch providers for a TMDB id directly (no MOPO movie row
     * needed) — used by the OTT Releases live merge for titles TMDB
     * reports that MOPO's catalog does not have yet. Same 24 h cache,
     * keyed by tmdb id instead of MOPO movie id.
     */
    public List<WatchProviderDto> getProvidersByTmdbId(int tmdbId, String countryCode) {
        String cacheKey = "tmdb-" + tmdbId + "-" + countryCode;

        CacheEntry cached = cache.get(cacheKey);
        if (cached != null && !cached.isExpired()) {
            log.debug("Watch providers for tmdb {} in {} returned from cache", tmdbId, countryCode);
            return cached.providers;
        }

        List<WatchProviderDto> providers = fetchFromTmdb(tmdbId, countryCode);
        cache.put(cacheKey, new CacheEntry(providers));

        return providers;
    }

    /**
     * Get available countries that have watch/provider data on TMDB.
     * This is a static list of supported countries.
     */
    public List<String> getAvailableCountries() {
        return List.of(
                "US", "GB", "CA", "AU", "NZ",
                "DE", "FR", "IT", "ES", "NL",
                "SE", "NO", "DK", "FI", "PL",
                "BR", "MX", "AR", "IN", "JP", "KR", "ZA"
        );
    }
}
