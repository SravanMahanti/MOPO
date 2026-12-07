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
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.Collectors;

@Service
public class TmdbService {

    private static final Logger logger = LoggerFactory.getLogger(TmdbService.class);

    private final RestTemplate restTemplate;
    private final MovieRepository movieRepository;
    private final TmdbClient tmdbClient;

    /** Cache TMDB search poster URLs by normalized title (avoid repeated API calls on list pages). */
    private final ConcurrentHashMap<String, Optional<String>> posterUrlByTitleCache = new ConcurrentHashMap<>();

    @Value("${tmdb.api-key:}")
    private String apiKey;

    @Value("${tmdb.base-url:https://api.themoviedb.org/3}")
    private String baseUrl;

    @Value("${tmdb.image-base-url:https://image.tmdb.org/t/p}")
    private String imageBaseUrl;

    public TmdbService(RestTemplate restTemplate, MovieRepository movieRepository) {
        this.restTemplate = restTemplate;
        this.movieRepository = movieRepository;
        this.tmdbClient = new TmdbClient(restTemplate);
    }

    public boolean isConfigured() {
        return apiKey != null && !apiKey.isBlank();
    }

    /**
     * Official TMDB videos for a movie (P2 GET /api/v1/movies/{movieId}/videos).
     * YouTube only, official first, then newest first. Never throws: an
     * unconfigured key, a TMDB failure, or a movie with no videos all come
     * back as an empty list so the movie page never 500s on this call.
     */
    public List<TmdbVideo> getMovieVideos(int tmdbId) {
        if (!isConfigured()) {
            return Collections.emptyList();
        }
        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId + "/videos")
                    .queryParam("api_key", apiKey)
                    .toUriString();

            TmdbVideosResponse response = tmdbClient.get(url, TmdbVideosResponse.class);
            if (response == null || response.results == null) {
                return Collections.emptyList();
            }
            return response.results.stream()
                    .filter(v -> "YouTube".equalsIgnoreCase(v.site))
                    .sorted(Comparator.comparing((TmdbVideoItem v) -> !Boolean.TRUE.equals(v.official))
                            .thenComparing(v -> v.publishedAt == null ? "" : v.publishedAt,
                                    Comparator.reverseOrder()))
                    .map(v -> {
                        TmdbVideo video = new TmdbVideo();
                        video.key = v.key;
                        video.name = v.name;
                        video.type = v.type;
                        video.official = Boolean.TRUE.equals(v.official);
                        video.publishedAt = v.publishedAt;
                        video.site = v.site;
                        return video;
                    })
                    .collect(Collectors.toList());
        } catch (Exception e) {
            logger.warn("TMDB videos failed for tmdbId {}: {}", tmdbId, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Telugu movies whose INDIA digital release (TMDB release type 4)
     * falls in [from, to] — the live half of the OTT Releases page.
     * Uses discover with with_release_type=4 + region=IN so the dates
     * are the Indian digital premieres, not theatrical dates.
     * Returns {@code null} when TMDB is unconfigured or the call fails
     * (so callers can tell "live check did not run" apart from "no
     * titles this week", which is an empty list); never throws.
     */
    public List<TmdbDiscoverItem> discoverDigitalReleases(LocalDate from, LocalDate to) {
        if (!isConfigured()) {
            return null;
        }
        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/discover/movie")
                    .queryParam("api_key", apiKey)
                    .queryParam("with_original_language", "te")
                    .queryParam("with_release_type", 4)
                    .queryParam("region", "IN")
                    .queryParam("release_date.gte", from.toString())
                    .queryParam("release_date.lte", to.toString())
                    // release_date (not primary_release_date): sorts by the
                    // most recent release date of any type, so a film whose
                    // theatrical run was months ago but which premieres
                    // digitally this week still lands on page 1.
                    .queryParam("sort_by", "release_date.desc")
                    .queryParam("include_adult", false)
                    .queryParam("page", 1)
                    .build(true).toUriString();

            TmdbDiscoverResponse response = tmdbClient.get(url, TmdbDiscoverResponse.class);
            if (response == null || response.results == null) {
                return Collections.emptyList();
            }
            return response.results;
        } catch (Exception e) {
            logger.warn("TMDB discover digital releases failed for {}..{}: {}", from, to, e.getMessage());
            return null;
        }
    }

    /**
     * The INDIA digital (type 4) release date of a movie — the date it
     * premiered on an Indian streaming platform — or null when there is
     * none, TMDB is unconfigured, or the call fails. Never throws.
     *
     * <p>Why this exists: {@link #discoverDigitalReleases} returns rows
     * whose {@code release_date} is the PRIMARY (usually theatrical) date,
     * so a film that played in theatres first and went digital this week
     * carries an old primary date. Using it as the OTT date silently drops
     * exactly the theatrical-then-digital premieres the OTT page exists
     * for (the live merge found 0 titles for that reason). The per-country
     * digital date only lives on /movie/{id}/release_dates.</p>
     */
    public LocalDate getIndiaDigitalReleaseDate(int tmdbId) {
        if (!isConfigured()) {
            return null;
        }
        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId + "/release_dates")
                    .queryParam("api_key", apiKey)
                    .toUriString();

            TmdbReleaseDatesResponse response = tmdbClient.get(url, TmdbReleaseDatesResponse.class);
            if (response == null || response.results == null) {
                return null;
            }
            LocalDate earliest = null;
            for (TmdbReleaseDatesCountry country : response.results) {
                if (!"IN".equalsIgnoreCase(country.iso31661)) {
                    continue;
                }
                if (country.releaseDates == null) {
                    continue;
                }
                for (TmdbReleaseDateEntry entry : country.releaseDates) {
                    // TMDB release type 4 = Digital.
                    if (entry.type != null && entry.type != 4) {
                        continue;
                    }
                    if (entry.releaseDate == null || entry.releaseDate.isBlank()) {
                        continue;
                    }
                    LocalDate d = parseReleaseDateTime(entry.releaseDate);
                    if (d != null && (earliest == null || d.isBefore(earliest))) {
                        earliest = d;
                    }
                }
            }
            return earliest;
        } catch (Exception e) {
            logger.warn("TMDB release dates failed for tmdbId {}: {}", tmdbId, e.getMessage());
            return null;
        }
    }

    /** TMDB release_dates entries carry ISO-8601 timestamps ("2026-12-09T00:00:00.000Z"). */
    private LocalDate parseReleaseDateTime(String raw) {
        try {
            return LocalDate.parse(raw.substring(0, 10));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Search for movies on TMDB by title.
     */
    public List<TmdbSearchResult> searchMovies(String query) {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; skipping search");
            return Collections.emptyList();
        }

        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/search/movie")
                    .queryParam("api_key", apiKey)
                    .queryParam("query", query)
                    .queryParam("include_adult", false)
                    .toUriString();

            TmdbSearchResponse response = restTemplate.getForObject(url, TmdbSearchResponse.class);
            if (response == null || response.results == null) {
                return Collections.emptyList();
            }

            return response.results.stream()
                    .limit(20)
                    .map(r -> {
                        TmdbSearchResult result = new TmdbSearchResult();
                        result.tmdbId = r.id;
                        result.title = r.title;
                        result.overview = r.overview;
                        result.releaseDate = r.releaseDate;
                        result.posterPath = r.posterPath != null ? imageBaseUrl + "/w342" + r.posterPath : null;
                        result.backdropPath = r.backdropPath != null ? imageBaseUrl + "/w780" + r.backdropPath : null;
                        result.voteAverage = r.voteAverage;
                        result.voteCount = r.voteCount;
                        result.popularity = r.popularity;
                        result.originalLanguage = r.originalLanguage;
                        result.alreadyImported = movieRepository.existsByTmdbId(r.id);
                        return result;
                    })
                    .collect(Collectors.toList());
        } catch (RestClientException e) {
            logger.error("TMDB search failed for query '{}': {}", query, e.getMessage());
            return Collections.emptyList();
        }
    }

    /**
     * Best-effort movie poster URL from TMDB search by title (for campaign/promotion cards when no local image).
     * Results are cached in memory. Returns empty if API is not configured or nothing matches.
     */
    public Optional<String> findPosterUrlForTitle(String title) {
        if (!isConfigured() || title == null || title.isBlank()) {
            return Optional.empty();
        }
        String key = title.trim().toLowerCase(Locale.ROOT);
        if (posterUrlByTitleCache.containsKey(key)) {
            return posterUrlByTitleCache.get(key);
        }
        List<TmdbSearchResult> results = searchMovies(title.trim());
        Optional<String> found = Optional.empty();
        for (TmdbSearchResult r : results) {
            if (r.posterPath != null && !r.posterPath.isBlank()) {
                found = Optional.of(r.posterPath);
                break;
            }
        }
        if (posterUrlByTitleCache.size() < 2048) {
            posterUrlByTitleCache.put(key, found);
        }
        return found;
    }

    /**
     * Fetch full movie details from TMDB, including credits, and persist to DB.
     */
    @Transactional
    public Optional<Movie> importMovie(int tmdbId) {
        if (!isConfigured()) {
            logger.warn("TMDB API key not configured; cannot import movie");
            return Optional.empty();
        }

        Optional<Movie> existing = movieRepository.findFirstByTmdbIdOrderByIdAsc(tmdbId);
        if (existing.isPresent()) {
            return refreshMovieFromTmdb(existing.get());
        }

        return fetchAndPersist(tmdbId, new Movie());
    }

    /**
     * Refresh an existing movie with latest TMDB data.
     */
    @Transactional
    public Optional<Movie> refreshMovieFromTmdb(Movie movie) {
        if (!isConfigured() || movie.getTmdbId() == null) {
            return Optional.of(movie);
        }
        return fetchAndPersist(movie.getTmdbId(), movie);
    }

    /**
     * Fetch movie details from TMDB and return as a map (for ratings integration).
     */
    public Optional<TmdbMovieDetails> getMovieDetails(int tmdbId) {
        if (!isConfigured()) {
            return Optional.empty();
        }

        try {
            String url = UriComponentsBuilder.fromHttpUrl(baseUrl + "/movie/" + tmdbId)
                    .queryParam("api_key", apiKey)
                    .toUriString();

            TmdbMovieResponse response = restTemplate.getForObject(url, TmdbMovieResponse.class);
            if (response == null) {
                return Optional.empty();
            }

            TmdbMovieDetails details = new TmdbMovieDetails();
            details.tmdbId = response.id;
            details.imdbId = response.imdbId;
            details.title = response.title;
            details.overview = response.overview;
            details.tagline = response.tagline;
            details.voteAverage = response.voteAverage;
            details.voteCount = response.voteCount;
            details.popularity = response.popularity;
            details.revenue = response.revenue;
            details.budget = response.budget;
            details.runtime = response.runtime;
            details.releaseDate = response.releaseDate;
            details.posterUrl = response.posterPath != null ? imageBaseUrl + "/w500" + response.posterPath : null;
            details.backdropUrl = response.backdropPath != null ? imageBaseUrl + "/w1280" + response.backdropPath : null;

            if (response.genres != null) {
                details.genres = response.genres.stream()
                        .map(g -> g.name)
                        .collect(Collectors.joining(", "));
            }

            return Optional.of(details);
        } catch (RestClientException e) {
            logger.error("Failed to fetch TMDB details for tmdbId {}: {}", tmdbId, e.getMessage());
            return Optional.empty();
        }
    }

    private Optional<Movie> fetchAndPersist(int tmdbId, Movie movie) {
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
                    logger.warn("Could not parse release date: {}", detail.releaseDate);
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
                    movie.setCast(castStr);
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

            Movie saved = movieRepository.save(movie);
            logger.info("Imported/refreshed movie from TMDB: {} (tmdbId={})", saved.getTitle(), tmdbId);
            return Optional.of(saved);

        } catch (RestClientException e) {
            logger.error("Failed to import movie from TMDB (tmdbId={}): {}", tmdbId, e.getMessage());
            return Optional.empty();
        }
    }

    // --- TMDB API Response DTOs ---

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbDiscoverResponse {
        public List<TmdbDiscoverItem> results;
        public Integer totalResults;
    }

    /** One row of a /discover/movie response (OTT Releases live merge). */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class TmdbDiscoverItem {
        public Integer id;
        public String title;
        @JsonProperty("original_language")
        public String originalLanguage;
        @JsonProperty("release_date")
        public String releaseDate;
        @JsonProperty("poster_path")
        public String posterPath;
        public String overview;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbReleaseDatesResponse {
        public List<TmdbReleaseDatesCountry> results;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbReleaseDatesCountry {
        @JsonProperty("iso_3166_1")
        public String iso31661;
        @JsonProperty("release_dates")
        public List<TmdbReleaseDateEntry> releaseDates;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbReleaseDateEntry {
        @JsonProperty("release_date")
        public String releaseDate;
        public Integer type;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbVideosResponse {
        public Integer id;
        public List<TmdbVideoItem> results;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbVideoItem {
        public String key;
        public String name;
        public String type;
        public String site;
        public Boolean official;
        @JsonProperty("published_at")
        public String publishedAt;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbSearchResponse {
        public List<TmdbSearchItem> results;
        @JsonProperty("total_results")
        public Integer totalResults;
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    static class TmdbSearchItem {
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

    // --- Public result DTOs ---

    /** One TMDB video, YouTube only (see {@link #getMovieVideos(int)}). */
    public static class TmdbVideo {
        public String key;
        public String name;
        public String type;
        public boolean official;
        public String publishedAt;
        public String site;

        public String getKey() { return key; }
        public String getName() { return name; }
        public String getType() { return type; }
        public boolean isOfficial() { return official; }
        public String getPublishedAt() { return publishedAt; }
        public String getSite() { return site; }
    }

    public static class TmdbSearchResult {
        public Integer tmdbId;
        public String title;
        public String overview;
        public String releaseDate;
        public String posterPath;
        public String backdropPath;
        public Double voteAverage;
        public Integer voteCount;
        public Double popularity;
        public String originalLanguage;
        public boolean alreadyImported;

        public Integer getTmdbId() { return tmdbId; }
        public String getTitle() { return title; }
        public String getOverview() { return overview; }
        public String getReleaseDate() { return releaseDate; }
        public String getPosterPath() { return posterPath; }
        public String getBackdropPath() { return backdropPath; }
        public Double getVoteAverage() { return voteAverage; }
        public Integer getVoteCount() { return voteCount; }
        public Double getPopularity() { return popularity; }
        public String getOriginalLanguage() { return originalLanguage; }
        public boolean isAlreadyImported() { return alreadyImported; }
    }

    public static class TmdbMovieDetails {
        public Integer tmdbId;
        public String imdbId;
        public String title;
        public String overview;
        public String tagline;
        public Double voteAverage;
        public Integer voteCount;
        public Double popularity;
        public Long revenue;
        public Long budget;
        public Integer runtime;
        public String releaseDate;
        public String posterUrl;
        public String backdropUrl;
        public String genres;
    }
}
