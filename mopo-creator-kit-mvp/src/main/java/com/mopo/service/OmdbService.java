package com.mopo.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

@Service
public class OmdbService {

    private static final Logger logger = LoggerFactory.getLogger(OmdbService.class);

    private final RestTemplate restTemplate;

    @Value("${omdb.api-key:}")
    private String apiKey;

    @Value("${omdb.base-url:https://www.omdbapi.com}")
    private String baseUrl;

    public OmdbService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Fetch movie data from OMDB by IMDb ID.
     * Returns ratings from IMDb, Rotten Tomatoes, and Metacritic.
     */
    public Optional<OmdbMovieData> getByImdbId(String imdbId) {
        if (!isConfigured() || imdbId == null || imdbId.isBlank()) {
            return Optional.empty();
        }

        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl)
                    .queryParam("apikey", apiKey)
                    .queryParam("i", imdbId)
                    .queryParam("plot", "short")
                    .toUriString();

            OmdbResponse response = restTemplate.getForObject(url, OmdbResponse.class);
            if (response == null || !"True".equalsIgnoreCase(response.response)) {
                logger.warn("OMDB returned no result for imdbId={}: {}",
                        imdbId, response != null ? response.error : "null response");
                return Optional.empty();
            }

            return Optional.of(mapResponse(response));
        } catch (RestClientException e) {
            logger.error("OMDB request failed for imdbId {}: {}", imdbId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Fetch movie data from OMDB by title.
     */
    public Optional<OmdbMovieData> getByTitle(String title) {
        if (!isConfigured() || title == null || title.isBlank()) {
            return Optional.empty();
        }

        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl)
                    .queryParam("apikey", apiKey)
                    .queryParam("t", title)
                    .queryParam("plot", "short")
                    .toUriString();

            OmdbResponse response = restTemplate.getForObject(url, OmdbResponse.class);
            if (response == null || !"True".equalsIgnoreCase(response.response)) {
                return Optional.empty();
            }

            return Optional.of(mapResponse(response));
        } catch (RestClientException e) {
            logger.error("OMDB request failed for title '{}': {}", title, e.getMessage());
            return Optional.empty();
        }
    }

    private OmdbMovieData mapResponse(OmdbResponse r) {
        OmdbMovieData data = new OmdbMovieData();
        data.title = r.title;
        data.imdbId = r.imdbId;
        data.rated = r.rated;
        data.plot = r.plot;
        data.awards = r.awards;
        data.boxOffice = r.boxOffice;
        data.production = r.production;

        data.imdbRating = parseDouble(r.imdbRating);
        data.imdbVotes = parseImdbVotes(r.imdbVotes);
        data.metascore = parseInt(r.metascore);

        data.ratings = new ArrayList<>();
        if (r.ratings != null) {
            for (OmdbRatingEntry entry : r.ratings) {
                OmdbRating rating = new OmdbRating();
                rating.source = entry.source;
                rating.value = entry.value;
                rating.normalizedRating = normalizeRating(entry.source, entry.value);
                data.ratings.add(rating);
            }
        }

        // Ensure IMDb is in ratings list (some OMDB responses have it, some don't)
        if (data.imdbRating != null && data.ratings.stream().noneMatch(r2 -> "Internet Movie Database".equals(r2.source))) {
            OmdbRating imdbR = new OmdbRating();
            imdbR.source = "Internet Movie Database";
            imdbR.value = r.imdbRating + "/10";
            imdbR.normalizedRating = data.imdbRating;
            data.ratings.add(0, imdbR);
        }

        return data;
    }

    /**
     * Normalizes a rating to a 0-10 scale regardless of source format.
     */
    private Double normalizeRating(String source, String value) {
        if (value == null || value.isBlank() || "N/A".equalsIgnoreCase(value)) {
            return null;
        }

        try {
            if ("Internet Movie Database".equals(source)) {
                return Double.parseDouble(value.split("/")[0]);
            } else if ("Rotten Tomatoes".equals(source)) {
                int pct = Integer.parseInt(value.replace("%", ""));
                return pct / 10.0;
            } else if ("Metacritic".equals(source)) {
                int score = Integer.parseInt(value.split("/")[0]);
                return score / 10.0;
            }
        } catch (NumberFormatException e) {
            logger.debug("Could not normalize rating: source={}, value={}", source, value);
        }
        return null;
    }

    private Double parseDouble(String val) {
        if (val == null || "N/A".equalsIgnoreCase(val)) return null;
        try {
            return Double.parseDouble(val);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseInt(String val) {
        if (val == null || "N/A".equalsIgnoreCase(val)) return null;
        try {
            return Integer.parseInt(val);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parseImdbVotes(String val) {
        if (val == null || "N/A".equalsIgnoreCase(val)) return null;
        try {
            return Integer.parseInt(val.replace(",", ""));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    // --- OMDB API Response DTOs ---

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class OmdbResponse {
        @JsonProperty("Title")
        public String title;
        @JsonProperty("imdbID")
        public String imdbId;
        @JsonProperty("imdbRating")
        public String imdbRating;
        @JsonProperty("imdbVotes")
        public String imdbVotes;
        @JsonProperty("Metascore")
        public String metascore;
        @JsonProperty("Rated")
        public String rated;
        @JsonProperty("Plot")
        public String plot;
        @JsonProperty("Awards")
        public String awards;
        @JsonProperty("BoxOffice")
        public String boxOffice;
        @JsonProperty("Production")
        public String production;
        @JsonProperty("Ratings")
        public List<OmdbRatingEntry> ratings;
        @JsonProperty("Response")
        public String response;
        @JsonProperty("Error")
        public String error;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class OmdbRatingEntry {
        @JsonProperty("Source")
        public String source;
        @JsonProperty("Value")
        public String value;
    }

    // --- Public result DTOs ---

    public static class OmdbMovieData {
        public String title;
        public String imdbId;
        public String rated;
        public String plot;
        public String awards;
        public String boxOffice;
        public String production;
        public Double imdbRating;
        public Integer imdbVotes;
        public Integer metascore;
        public List<OmdbRating> ratings;

        public String getTitle() { return title; }
        public String getImdbId() { return imdbId; }
        public String getRated() { return rated; }
        public String getPlot() { return plot; }
        public String getAwards() { return awards; }
        public String getBoxOffice() { return boxOffice; }
        public String getProduction() { return production; }
        public Double getImdbRating() { return imdbRating; }
        public Integer getImdbVotes() { return imdbVotes; }
        public Integer getMetascore() { return metascore; }
        public List<OmdbRating> getRatings() { return ratings; }
    }

    public static class OmdbRating {
        public String source;
        public String value;
        public Double normalizedRating;

        public String getSource() { return source; }
        public String getValue() { return value; }
        public Double getNormalizedRating() { return normalizedRating; }
    }
}
