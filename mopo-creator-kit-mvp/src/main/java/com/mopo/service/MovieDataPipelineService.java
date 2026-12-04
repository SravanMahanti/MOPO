package com.mopo.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import com.mopo.entity.Movie;
import com.mopo.entity.TmdbSyncCursor;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.TmdbSyncCursorRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeParseException;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class MovieDataPipelineService {

    private static final Logger logger = LoggerFactory.getLogger(MovieDataPipelineService.class);

    private final RestTemplate restTemplate;
    private final MovieRepository movieRepository;
    private final TmdbSyncCursorRepository cursorRepository;
    private final TmdbClient tmdbClient;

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

    /** Telugu catalogue: original language code + display language for TMDB calls. */
    private static final RegionConfig TELUGU_REGION = new RegionConfig("IN", "te-IN", "Telugu");

    public MovieDataPipelineService(RestTemplate restTemplate, MovieRepository movieRepository,
                                    TmdbSyncCursorRepository cursorRepository) {
        this.restTemplate = restTemplate;
        this.movieRepository = movieRepository;
        this.cursorRepository = cursorRepository;
        this.tmdbClient = new TmdbClient(restTemplate);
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
     * Import every Telugu-language film from TMDB via {@code /discover/movie}
     * with {@code with_original_language=te}, paging through ALL result
     * pages (up to TMDBs 500-page cap — deliberately NOT capped at
     * {@link #importMaxPages}). New films only: TMDB ids already in the DB
     * are skipped using the same batched dedupe as the region import, so
     * re-running is safe. Each new film is imported in its own transaction
     * (via {@link #importMovieFromTmdb}), so a crash or failed page resumes
     * mid-stream on the next run instead of rolling everything back.
     * Returns the count of newly imported movies.
     */
    public int importAllTeluguMovies() {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; cannot import Telugu movies");
            return 0;
        }

        int imported = 0;
        Set<Integer> alreadyImported = new HashSet<>();
        int page = 1;
        int totalPages = Integer.MAX_VALUE;

        while (page <= totalPages && page <= 500) {
            TmdbMovieListResponse response;
            try {
                String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/discover/movie")
                        .queryParam("api_key", apiKey)
                        .queryParam("with_original_language", "te")
                        .queryParam("language", TELUGU_REGION.languageCode)
                        .queryParam("sort_by", "popularity.desc")
                        .queryParam("include_adult", false)
                        .queryParam("page", page)
                        .toUriString();

                response = tmdbClient.get(url, TmdbMovieListResponse.class);
            } catch (RestClientException e) {
                logger.error("Failed to fetch Telugu discover page {}: {} — stopping Telugu import " +
                        "({} imported so far; re-runs resume via dedupe)", page, e.getMessage(), imported);
                break;
            }

            if (response == null || response.results == null || response.results.isEmpty()) {
                logger.debug("No results for Telugu discover page {}", page);
                break;
            }

            if (response.totalPages != null) {
                totalPages = response.totalPages;
            }

            // One batched existence check for the whole page (same pattern as the region import).
            List<Integer> pageIds = response.results.stream()
                    .map(item -> item.id)
                    .filter(id -> id != null && id > 0)
                    .collect(Collectors.toList());
            Set<Integer> existingIds = movieRepository.findAllByTmdbIdIn(pageIds).stream()
                    .map(Movie::getTmdbId)
                    .filter(id -> id != null)
                    .collect(Collectors.toSet());

            for (TmdbMovieListItem item : response.results) {
                if (item.id == null || item.id <= 0) {
                    continue;
                }

                // Skip ids already imported in this session or already in the DB.
                if (alreadyImported.contains(item.id) || existingIds.contains(item.id)) {
                    alreadyImported.add(item.id);
                    continue;
                }

                // Import the movie (full details + credits, one call per film).
                Optional<Movie> importedMovie = importMovieFromTmdb(item.id, TELUGU_REGION);
                if (importedMovie.isPresent()) {
                    imported++;
                    alreadyImported.add(item.id);
                }
            }

            if (page % 10 == 0) {
                logger.info("Telugu import progress: page {}/{} — {} new movies so far", page, totalPages, imported);
            }
            page++;
        }

        logger.info("Telugu import complete. Imported {} new Telugu movies", imported);
        return imported;
    }

    /**
     * True when the Telugu catalogue is (essentially) fully imported: the
     * number of movies with original language "te" is at least 99% of TMDB's
     * current Telugu discover total. The 1% tolerance covers the odd film
     * whose detail call permanently fails (removed from TMDB, etc.) so a
     * handful of failures can't make every deploy re-run the whole import.
     * Returns false (not complete) when the TMDB total can't be determined,
     * so the import runs and dedupes — the safe default.
     */
    public boolean isTeluguImportComplete() {
        Integer total = fetchTeluguTotalCount();
        if (total == null || total <= 0) {
            return false;
        }
        long have = movieRepository.countByOriginalLanguage("te");
        return have >= Math.round(total * 0.99);
    }

    /**
     * One cheap discover call (page 1 only) just to read TMDB's current
     * Telugu total — no movies are imported here.
     */
    private Integer fetchTeluguTotalCount() {
        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/discover/movie")
                    .queryParam("api_key", apiKey)
                    .queryParam("with_original_language", "te")
                    .queryParam("include_adult", false)
                    .queryParam("page", 1)
                    .toUriString();
            TmdbMovieListResponse response = tmdbClient.get(url, TmdbMovieListResponse.class);
            return response != null ? response.totalResults : null;
        } catch (RestClientException e) {
            logger.warn("Could not fetch Telugu discover total: {}", e.getMessage());
            return null;
        }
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

                TmdbMovieListResponse response = tmdbClient.get(url, TmdbMovieListResponse.class);

                if (response == null || response.results == null || response.results.isEmpty()) {
                    logger.debug("No results for endpoint={}, region={}, page={}", endpoint, region.regionCode, page);
                    break;
                }

                // One batched existence check for the whole page instead of
                // one existsByTmdbId query per movie.
                List<Integer> pageIds = response.results.stream()
                        .map(item -> item.id)
                        .filter(id -> id != null && id > 0)
                        .collect(Collectors.toList());
                Set<Integer> existingIds = movieRepository.findAllByTmdbIdIn(pageIds).stream()
                        .map(Movie::getTmdbId)
                        .filter(id -> id != null)
                        .collect(Collectors.toSet());

                for (TmdbMovieListItem item : response.results) {
                    if (item.id == null || item.id <= 0) {
                        continue;
                    }

                    // Check if already imported in this session
                    if (alreadyImported.contains(item.id)) {
                        continue;
                    }

                    // Check if exists in database (batched above)
                    if (existingIds.contains(item.id)) {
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
     * One HTTP call: {@code append_to_response=credits} folds the credits
     * fetch into the details call. A second import of the same TMDB id
     * returns the existing row (guarded by the pre-save check and, for a
     * concurrent import, by the unique constraint on {@code movie.tmdb_id}).
     */
    @Transactional
    public Optional<Movie> importMovieFromTmdb(int tmdbId, RegionConfig region) {
        Optional<Movie> existing = movieRepository.findFirstByTmdbIdOrderByIdAsc(tmdbId);
        if (existing.isPresent()) {
            return existing;
        }

        try {
            String detailUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId)
                    .queryParam("api_key", apiKey)
                    .queryParam("append_to_response", "credits")
                    .toUriString();

            TmdbMovieResponse detail = tmdbClient.get(detailUrl, TmdbMovieResponse.class);

            if (detail == null) {
                return Optional.empty();
            }

            Movie movie = new Movie();
            populateMovieFromTmdbResponse(movie, detail, detail.credits);

            try {
                // Flush now so a concurrent duplicate surfaces here, inside
                // the catch below, instead of at transaction commit.
                Movie saved = movieRepository.saveAndFlush(movie);
                logger.debug("Imported movie from TMDB: {} (tmdbId={})", saved.getTitle(), tmdbId);
                return Optional.of(saved);
            } catch (DataIntegrityViolationException e) {
                // A concurrent import inserted the same tmdbId first; the
                // unique constraint did its job — treat as "already imported".
                // (No re-query here: the failed flush leaves this transaction
                // rollback-only, so the row is left for the next read.)
                logger.debug("Movie tmdbId={} was imported concurrently; skipping duplicate insert", tmdbId);
                return Optional.empty();
            }

        } catch (RestClientException e) {
            logger.error("Failed to import movie from TMDB (tmdbId={}): {}", tmdbId, e.getMessage());
            return Optional.empty();
        }
    }

    /**
     * Fetch and update movies that have changed since the last update, using
     * TMDBs {@code /movie/changes} endpoint with a persisted cursor
     * ({@link TmdbSyncCursor}). Pages through all results in the change
     * window, refreshes each changed movie id that exists locally (unknown
     * ids are skipped — the changes feed is not used to import the whole
     * catalogue), and persists the cursor only after each page succeeds, so
     * a crash or a failed page resumes mid-stream instead of skipping
     * changes. A failed page (after {@link TmdbClient}s retries) stops the
     * run; the cursor still points at the last good page.
     */
    @Transactional
    public int deltaUpdateMovies() {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; cannot update movies");
            return 0;
        }

        LocalDate endDate = LocalDate.now();
        TmdbSyncCursor cursor = cursorRepository.findById(TmdbSyncCursor.SINGLETON_ID)
                .orElseGet(() -> new TmdbSyncCursor(null, 0));
        LocalDate startDate = cursor.getLastChangeDate() != null
                ? cursor.getLastChangeDate()
                : endDate.minusDays(14);
        int page = Math.max(1, cursor.getLastPage() + 1);

        logger.info("Starting TMDB delta update: changes {} to {}, resuming at page {}",
                startDate, endDate, page);

        int updated = 0;
        while (true) {
            TmdbChangesResponse response;
            try {
                String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/changes")
                        .queryParam("api_key", apiKey)
                        .queryParam("start_date", startDate)
                        .queryParam("end_date", endDate)
                        .queryParam("page", page)
                        .toUriString();
                response = tmdbClient.get(url, TmdbChangesResponse.class);
            } catch (RestClientException e) {
                logger.error("TMDB /movie/changes page {} failed ({} to {}): {} — " +
                        "stopping delta update; cursor stays at page {} so the next run resumes here",
                        page, startDate, endDate, e.getMessage(), page - 1);
                break;
            }

            if (response == null || response.results == null) {
                logger.warn("TMDB /movie/changes page {} returned no results; stopping delta update", page);
                break;
            }

            for (TmdbChangesItem item : response.results) {
                if (item.id == null || item.id <= 0 || Boolean.TRUE.equals(item.adult)) {
                    continue;
                }
                if (!movieRepository.existsByTmdbId(item.id)) {
                    // Unknown to us — the changes feed refreshes local
                    // movies only; it does not import the catalogue.
                    continue;
                }
                try {
                    Optional<Movie> refreshed = refreshMovieFromTmdb(item.id);
                    if (refreshed.isPresent()) {
                        updated++;
                    }
                } catch (Exception e) {
                    logger.debug("Failed to refresh movie tmdbId={}: {}", item.id, e.getMessage());
                }
            }

            // Page succeeded: advance the cursor before moving on, so a
            // crash resumes after this page rather than re-doing or skipping it.
            cursor.setLastChangeDate(startDate);
            cursor.setLastPage(page);
            cursor.setUpdatedAt(LocalDateTime.now());
            cursorRepository.save(cursor);

            int totalPages = response.totalPages != null ? response.totalPages : page;
            if (page >= totalPages) {
                // Window complete: next run starts a fresh window at endDate.
                cursor.setLastChangeDate(endDate);
                cursor.setLastPage(0);
                cursor.setUpdatedAt(LocalDateTime.now());
                cursorRepository.save(cursor);
                break;
            }
            page++;
        }

        logger.info("Delta update complete. Updated {} movies", updated);
        return updated;
    }

    /**
     * Refresh a movies data from TMDB.
     */
    @Transactional
    public Optional<Movie> refreshMovieFromTmdb(int tmdbId) {
        Optional<Movie> existing = movieRepository.findFirstByTmdbIdOrderByIdAsc(tmdbId);
        if (existing.isEmpty()) {
            return Optional.empty();
        }

        Movie movie = existing.get();

        try {
            // One call: append_to_response=credits folds credits into details.
            String detailUrl = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId)
                    .queryParam("api_key", apiKey)
                    .queryParam("append_to_response", "credits")
                    .toUriString();

            TmdbMovieResponse detail = tmdbClient.get(detailUrl, TmdbMovieResponse.class);

            if (detail == null) {
                return Optional.of(movie);
            }

            populateMovieFromTmdbResponse(movie, detail, detail.credits);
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
        movie.setOriginalLanguage(detail.originalLanguage);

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
        @JsonProperty("total_results")
        public Integer totalResults;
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
        @JsonProperty("original_language")
        public String originalLanguage;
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
        /** Credits folded in via append_to_response=credits (null on plain detail calls). */
        public TmdbCreditsResponse credits;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbChangesResponse {
        public List<TmdbChangesItem> results;
        public Integer page;
        @JsonProperty("total_pages")
        public Integer totalPages;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbChangesItem {
        public Integer id;
        public Boolean adult;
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
