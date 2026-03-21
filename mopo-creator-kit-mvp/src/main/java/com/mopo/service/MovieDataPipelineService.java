package com.mopo.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MovieDataPipelineService {

    private static final Logger logger = LoggerFactory.getLogger(MovieDataPipelineService.class);

    private final RestTemplate restTemplate;
    private final MovieRepository movieRepository;

    @Value("${tmdb.api-key:}")
    private String apiKey;

    @Value("${tmdb.base-url:https://api.themoviedb.org/3}")
    private String baseUrl;

    @Value("${tmdb.image-base-url:https://image.tmdb.org/t/p}")
    private String imageBaseUrl;

    @Value("${mopo.movie-pipeline.import-max-pages:5}")
    private int importMaxPages;

    private static final int MOVIES_PER_REGION = 150;

    // Region configuration: (region_code, language_code, display_name)
    private static final Map<String, RegionConfig> REGIONS = new LinkedHashMap<>();

    static {
        REGIONS.put("US", new RegionConfig("US", "en-US", "United States"));
        REGIONS.put("IN", new RegionConfig("IN", "hi-IN", "India (Bollywood)"));
        REGIONS.put("KR", new RegionConfig("KR", "ko-KR", "South Korea"));
        REGIONS.put("JP", new RegionConfig("JP", "ja-JP", "Japan"));
        REGIONS.put("GB", new RegionConfig("GB", "en-GB", "United Kingdom"));
        REGIONS.put("FR", new RegionConfig("FR", "fr-FR", "France"));
        REGIONS.put("NG", new RegionConfig("NG", "en-NG", "Nigeria (Nollywood)"));
    }

    public MovieDataPipelineService(RestTemplate restTemplate, MovieRepository movieRepository) {
        this.restTemplate = restTemplate;
        this.movieRepository = movieRepository;
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Bulk-load movies across all configured regions.
     * Fetches popular, top-rated, and now-playing movies for each region.
     * Returns count of newly imported movies (not counting duplicates).
     */
    @Transactional
    public int bulkImportMoviesByRegion() {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; cannot import movies");
            return 0;
        }

        int totalImported = 0;

        for (String regionCode : REGIONS.keySet()) {
            RegionConfig region = REGIONS.get(regionCode);
            logger.info("Starting movie import for region: {} ({})", region.displayName, regionCode);

            int regionCount = 0;
            Set<Integer> importedTmdbIds = new HashSet<>();

            // Fetch popular movies
            regionCount += importMoviesFromEndpoint(region, "/movie/popular", importedTmdbIds);

            // Fetch top-rated movies
            regionCount += importMoviesFromEndpoint(region, "/movie/top_rated", importedTmdbIds);

            // Fetch now-playing movies
            regionCount += importMoviesFromEndpoint(region, "/movie/now_playing", importedTmdbIds);

            logger.info("Completed movie import for region: {} - imported {} new movies", region.displayName, regionCount);
            totalImported += regionCount;
        }

        logger.info("Bulk import complete. Total new movies imported: {}", totalImported);
        return totalImported;
    }

    /**
     * Import movies from a specific TMDB endpoint for a region.
     * Paginates through results and avoids duplicates by tracking TMDB IDs.
     */
    private int importMoviesFromEndpoint(RegionConfig region, String endpoint, Set<Integer> alreadyImported) {
        int imported = 0;

        int maxPages = Math.max(1, Math.min(importMaxPages, 20));
        for (int page = 1; page <= maxPages; page++) {
            try {
                String url = UriComponentsBuilder.fromHttpUrl(baseUrl + endpoint)
                        .queryParam("api_key", apiKey)
                        .queryParam("region", region.regionCode)
                        .queryParam("language", region.languageCode)
                        .queryParam("page", page)
                        .queryParam("include_adult", false)
                        .toUriString();

                TmdbMovieListResponse response = restTemplate.getForObject(url, TmdbMovieListResponse.class);

                if (response == null || response.results == null || response.results.isEmpty()) {
                    logger.debug("No results for endpoint={}, region={}, page={}", endpoint, region.regionCode, page);
                    break;
                }

                for (TmdbMovieListItem item : response.results) {
                    if (item.id == null || item.id <= 0) {
                        continue;
                    }

                    // Check if already imported in this session
                    if (alreadyImported.contains(item.id)) {
                        continue;
                    }

                    // Check if exists in database
                    if (movieRepository.existsByTmdbId(item.id)) {
                        alreadyImported.add(item.id);
                        continue;
                    }

                    // Import the movie
                    Optional<Movie> imported_movie = importMovieFromTmdb(item.id, region);
                    if (imported_movie.isPresent()) {
                        imported++;
                        alreadyImported.add(item.id);
                    }
                }
            } catch (RestClientException e) {
                logger.error("Failed to fetch movies from endpoint={}, region={}, page={}: {}",
                        endpoint, region.regionCode, page, e.getMessage());
                break;
            }
        }

        return imported;
    }

    /**
     * Import a single movie by TMDB ID with full details and credits.
     */
    @Transactional
    public Optional<Movie> importMovieFromTmdb(int tmdbId, RegionConfig region) {
        try {
            String detailUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId)
                    .queryParam("api_key", apiKey)
                    .toUriString();
            String creditsUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId + "/credits")
                    .queryParam("api_key", apiKey)
                    .toUriString();

            TmdbMovieResponse detail = restTemplate.getForObject(detailUrl, TmdbMovieResponse.class);
            TmdbCreditsResponse credits = restTemplate.getForObject(creditsUrl, TmdbCreditsResponse.class);

            if (detail == null) {
                return Optional.empty();
            }

            Movie movie = new Movie();
            populateMovieFromTmdbResponse(movie, detail, credits);

            Movie saved = movieRepository.save(movie);
            logger.debug("Imported movie from TMDB: {} (tmdbId={})", saved.getTitle(), tmdbId);
            return Optional.of(saved);

        } catch (RestClientException e) {
            logger.error("Failed to import movie from TMDB (tmdbId={}): {}", tmdbId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Fetch and update movies that have changed since the last update.
     * Uses /movie/latest endpoint (though TMDB doesn't provide a proper delta endpoint).
     * In a real scenario, you'd track lastModified timestamps per movie.
     */
    @Transactional
    public int deltaUpdateMovies() {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; cannot update movies");
            return 0;
        }

        logger.info("Starting delta update of movies");

        // In a real implementation, you'd:
        // 1. Fetch recently modified movies from /movie/changes?start_date=XXX&end_date=YYY
        // 2. For each changed movie, refresh it via importMovieFromTmdb
        // For now, we just refresh a sample of popular movies

        int updated = 0;
        List<Movie> topMovies = movieRepository.findAllByPopularity();

        for (Movie movie : topMovies.stream().limit(20).collect(Collectors.toList())) {
            if (movie.getTmdbId() != null) {
                try {
                    Optional<Movie> refreshed = refreshMovieFromTmdb(movie.getTmdbId());
                    if (refreshed.isPresent()) {
                        updated++;
                    }
                } catch (Exception e) {
                    logger.debug("Failed to refresh movie {}: {}", movie.getId(), e.getMessage());
                }
            }
        }

        logger.info("Delta update complete. Updated {} movies", updated);
        return updated;
    }

    /**
     * Refresh a movie's data from TMDB.
     */
    @Transactional
    public Optional<Movie> refreshMovieFromTmdb(int tmdbId) {
        Optional<Movie> existing = movieRepository.findFirstByTmdbIdOrderByIdAsc(tmdbId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }

        Movie movie = existing.get();

        try {
            String detailUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId)
                    .queryParam("api_key", apiKey)
                    .toUriString();
            String creditsUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId + "/credits")
                    .queryParam("api_key", apiKey)
                    .toUriString();

            TmdbMovieResponse detail = restTemplate.getForObject(detailUrl, TmdbMovieResponse.class);
            TmdbCreditsResponse credits = restTemplate.getForObject(creditsUrl, TmdbCreditsResponse.class);

            if (detail == null) {
                return Optional.of(movie);
            }

            populateMovieFromTmdbResponse(movie, detail, credits);
            Movie updated = movieRepository.save(movie);
            logger.debug("Refreshed movie from TMDB: {} (tmdbId={})", updated.getTitle(), tmdbId);
            return Optional.of(updated);

        } catch (RestClientException e) {
            logger.error("Failed to refresh movie (tmdbId={}): {}", tmdbId, e.getMessage());
            return Optional.of(movie);
        }
    }

    /**
     * Populate a Movie entity from TMDB response data.
     */
    private void populateMovieFromTmdbResponse(Movie movie, TmdbMovieResponse detail, TmdbCreditsResponse credits) {
        movie.setTmdbId(detail.id);
        movie.setImdbId(detail.imdbId);
        movie.setTitle(detail.title);
        movie.setDescription(detail.overview);
        movie.setTagline(detail.tagline);

        if (detail.posterPath != null) {
            movie.setPosterUrl(imageBaseUrl + "/w500" + detail.posterPath);
        }
        if (detail.backdropPath != null) {
            movie.setBannerUrl(imageBaseUrl + "/w1280" + detail.backdropPath);
        }

        if (detail.genres != null && !detail.genres.isEmpty()) {
            movie.setGenre(detail.genres.stream().map(g -> g.name).collect(Collectors.joining(", ")));
        }
        if (detail.spokenLanguages != null && !detail.spokenLanguages.isEmpty()) {
            movie.setLanguage(detail.spokenLanguages.stream()
                    .map(l -> l.englishName != null ? l.englishName : l.name)
                    .collect(Collectors.joining(", ")));
        }

        if (detail.releaseDate != null && !detail.releaseDate.isBlank()) {
            try {
                movie.setReleaseDate(LocalDate.parse(detail.releaseDate));
            } catch (DateTimeParseException e) {
                logger.debug("Could not parse release date: {}", detail.releaseDate);
            }
        }

        movie.setRuntimeMinutes(detail.runtime);
        movie.setTmdbRating(detail.voteAverage);
        movie.setTmdbVoteCount(detail.voteCount);
        movie.setPopularity(detail.popularity);

        if (detail.budget != null && detail.budget > 0) {
            movie.setBudget(BigDecimal.valueOf(detail.budget));
        }
        if (detail.revenue != null && detail.revenue > 0) {
            movie.setRevenue(BigDecimal.valueOf(detail.revenue));
        }

        if (credits != null) {
            if (credits.cast != null) {
                String castStr = credits.cast.stream()
                        .limit(10)
                        .map(c -> c.name)
                        .collect(Collectors.joining(", "));
                if (!castStr.isBlank()) {
                    movie.setCast(castStr);
                }
            }
            if (credits.crew != null) {
                credits.crew.stream()
                        .filter(c -> "Director".equals(c.job))
                        .findFirst()
                        .ifPresent(d -> movie.setDirector(d.name));

                String producers = credits.crew.stream()
                        .filter(c -> "Producer".equals(c.job))
                        .limit(3)
                        .map(c -> c.name)
                        .collect(Collectors.joining(", "));
                if (!producers.isBlank()) {
                    movie.setProducer(producers);
                }
            }
        }
    }

    // ===== TMDB API Response DTOs =====

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbMovieListResponse {
        public List<TmdbMovieListItem> results;
        public Integer page;
        @JsonProperty("total_pages")
        public Integer totalPages;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbMovieListItem {
        public Integer id;
        public String title;
        public String overview;
        @JsonProperty("release_date")
        public String releaseDate;
        @JsonProperty("poster_path")
        public String posterPath;
        @JsonProperty("backdrop_path")
        public String backdropPath;
        @JsonProperty("vote_average")
        public Double voteAverage;
        @JsonProperty("vote_count")
        public Integer voteCount;
        public Double popularity;
        @JsonProperty("original_language")
        public String originalLanguage;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbMovieResponse {
        public Integer id;
        @JsonProperty("imdb_id")
        public String imdbId;
        public String title;
        public String overview;
        public String tagline;
        @JsonProperty("release_date")
        public String releaseDate;
        @JsonProperty("poster_path")
        public String posterPath;
        @JsonProperty("backdrop_path")
        public String backdropPath;
        @JsonProperty("vote_average")
        public Double voteAverage;
        @JsonProperty("vote_count")
        public Integer voteCount;
        public Double popularity;
        public Long revenue;
        public Long budget;
        public Integer runtime;
        public List<TmdbGenre> genres;
        @JsonProperty("spoken_languages")
        public List<TmdbLanguage> spokenLanguages;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbGenre {
        public Integer id;
        public String name;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbLanguage {
        public String name;
        @JsonProperty("english_name")
        public String englishName;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbCreditsResponse {
        public List<TmdbCastMember> cast;
        public List<TmdbCrewMember> crew;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbCastMember {
        public String name;
        public String character;
        public Integer order;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbCrewMember {
        public String name;
        public String job;
        public String department;
    }

    /**
     * Region configuration holder.
     */
    static class RegionConfig {
        String regionCode;
        String languageCode;
        String displayName;

        RegionConfig(String regionCode, String languageCode, String displayName) {
            this.regionCode = regionCode;
            this.languageCode = languageCode;
            this.displayName = displayName;
        }
    }
}
