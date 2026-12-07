package com.mopo.service;

import com.mopo.dto.WatchProviderDto;
import com.mopo.dto.api.OttReleaseDto;
import com.mopo.dto.api.OttReleasesResponse;
import com.mopo.entity.Movie;
import com.mopo.entity.OttRelease;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.OttReleaseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.TemporalAdjusters;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Weekly Telugu OTT releases: curated seed rows (ott_release table) merged
 * with live TMDB digital-release results, grouped by platform.
 *
 * <p>Data model, cheapest first: (1) the curated table is the source of
 * truth for the week — it is what makes the page complete, because TMDB's
 * Telugu digital-release coverage is patchy and no canonical feed exists;
 * (2) TMDB discover (digital releases, type 4, region IN) adds titles
 * the curators missed, but only Telugu-original ones — a non-Telugu
 * original cannot be confirmed as Telugu-dubbed from TMDB alone, so
 * those stay manual-only; (3) no paid API is used.</p>
 *
 * <p>Honesty rules: a title is never invented. Manual rows win every
 * conflict. When TMDB is unconfigured or its call fails, the response
 * says {@code tmdbLive=false} and the page shows the curated list only.
 * The merged result is cached in memory for 6 hours (manual rows only
 * change on deploy, which clears the cache).</p>
 */
@Service
public class OttReleaseService {

    private static final Logger log = LoggerFactory.getLogger(OttReleaseService.class);

    /** The week is an Indian week: Monday–Sunday in Asia/Kolkata. */
    public static final ZoneId WEEK_ZONE = ZoneId.of("Asia/Kolkata");

    /** "Still new" covers the 21 days before this week's Monday. */
    static final int STILL_NEW_DAYS = 21;

    /** "Coming soon" covers the 30 days after this week's Sunday. */
    static final int COMING_SOON_DAYS = 30;

    /** Cap on TMDB titles merged per week — bounds the provider lookups. */
    static final int MAX_TMDB_TITLES = 10;

    /** Merged-result cache TTL: manual rows change only on deploy. */
    static final long CACHE_TTL_MINUTES = 360;

    /** TMDB poster CDN for titles not in MOPO's catalog (no poster stored). */
    static final String TMDB_POSTER_BASE = "https://image.tmdb.org/t/p/w342";

    /** TMDB provider_name -> display name used on the page. */
    static final Map<String, String> PLATFORM_DISPLAY = Map.of(
            "Sony Liv", "SonyLIV",
            "Amazon Prime Video", "Prime Video",
            "Disney Plus Hotstar", "JioHotstar"
    );

    /** Fixed platform order for the page; anything else sorts alphabetically after these. */
    static final List<String> PLATFORM_ORDER = List.of(
            "Netflix", "Prime Video", "ZEE5", "SonyLIV", "aha", "Sun NXT", "ETV Win", "JioHotstar");

    private final OttReleaseRepository ottReleaseRepository;
    private final MovieRepository movieRepository;
    private final TmdbService tmdbService;
    private final WatchProviderService watchProviderService;

    private volatile CachedResponse cache;

    private record CachedResponse(OttReleasesResponse response, Instant cachedAt) {
        boolean isExpired() {
            return Instant.now().isAfter(cachedAt.plusSeconds(CACHE_TTL_MINUTES * 60));
        }
    }

    /** Monday–Sunday week containing {@code today}. */
    public record WeekWindow(LocalDate start, LocalDate end) {
    }

    public OttReleaseService(OttReleaseRepository ottReleaseRepository,
                             MovieRepository movieRepository,
                             TmdbService tmdbService,
                             WatchProviderService watchProviderService) {
        this.ottReleaseRepository = ottReleaseRepository;
        this.movieRepository = movieRepository;
        this.tmdbService = tmdbService;
        this.watchProviderService = watchProviderService;
    }

    /** Monday–Sunday week containing the given date (pure, unit-tested). */
    public static WeekWindow weekWindow(LocalDate today) {
        LocalDate monday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY));
        return new WeekWindow(monday, monday.plusDays(6));
    }

    /** Title key for matching/dedupe: lowercase, letters and digits only. */
    static String normalizeTitle(String title) {
        if (title == null) {
            return "";
        }
        StringBuilder out = new StringBuilder(title.length());
        for (int i = 0; i < title.length(); i++) {
            char c = Character.toLowerCase(title.charAt(i));
            if (Character.isLetterOrDigit(c)) {
                out.append(c);
            }
        }
        return out.toString();
    }

    /** Test seam: drop the merged-result cache (public so controller tests can reset it). */
    public void clearCache() {
        cache = null;
    }

    public OttReleasesResponse getWeeklyReleases() {
        CachedResponse hit = cache;
        if (hit != null && !hit.isExpired()) {
            return hit.response();
        }
        OttReleasesResponse response = buildWeeklyReleases();
        cache = new CachedResponse(response, Instant.now());
        return response;
    }

    private OttReleasesResponse buildWeeklyReleases() {
        LocalDate today = LocalDate.now(WEEK_ZONE);
        WeekWindow week = weekWindow(today);

        // 1. Curated rows, enriched with catalog data (poster, movie link).
        List<OttReleaseDto> entries = new ArrayList<>();
        Set<String> manualTitles = new HashSet<>();
        for (OttRelease row : ottReleaseRepository.findAllByOrderByOttReleaseDateDesc()) {
            OttReleaseDto dto = OttReleaseDto.fromManual(row);
            enrichFromCatalog(dto, row.getTmdbId());
            entries.add(dto);
            manualTitles.add(normalizeTitle(row.getTitle()));
        }

        // 2. Live TMDB merge: Telugu-original digital premieres this week
        // that the curators did not already list. Any failure leaves the
        // curated list untouched and tmdbLive=false.
        boolean tmdbLive = false;
        int tmdbTitlesFound = 0;
        try {
            List<TmdbService.TmdbDiscoverItem> discovered =
                    tmdbService.discoverDigitalReleases(week.start(), week.end());
            if (discovered != null) {
                tmdbLive = true;
                int considered = 0;
                for (TmdbService.TmdbDiscoverItem item : discovered) {
                    if (considered >= MAX_TMDB_TITLES) {
                        break;
                    }
                    if (item == null || item.title == null || item.title.isBlank()) {
                        continue;
                    }
                    // Only Telugu originals: TMDB cannot confirm Telugu
                    // audio for a non-Telugu original, so those stay
                    // manual-only rather than risking a wrong "dubbed" flag.
                    if (!"te".equalsIgnoreCase(item.originalLanguage)) {
                        continue;
                    }
                    if (manualTitles.contains(normalizeTitle(item.title))) {
                        continue;
                    }
                    considered++;
                    Optional<OttReleaseDto> merged = toTmdbEntry(item, week);
                    if (merged.isPresent()) {
                        entries.add(merged.get());
                        tmdbTitlesFound++;
                    }
                }
            }
        } catch (Exception e) {
            log.warn("OTT live TMDB merge failed, serving curated list only: {}", e.getMessage());
            tmdbLive = false;
        }

        // 3. Bucket by date, then group each bucket by platform.
        List<OttReleaseDto> thisWeek = new ArrayList<>();
        List<OttReleaseDto> stillNew = new ArrayList<>();
        List<OttReleaseDto> comingSoon = new ArrayList<>();
        LocalDate stillNewFrom = week.start().minusDays(STILL_NEW_DAYS);
        LocalDate comingSoonTo = week.end().plusDays(COMING_SOON_DAYS);
        for (OttReleaseDto dto : entries) {
            LocalDate d = dto.getOttReleaseDate();
            if (d == null) {
                continue;
            }
            if (!d.isBefore(week.start()) && !d.isAfter(week.end())) {
                thisWeek.add(dto);
            } else if (!d.isBefore(stillNewFrom) && d.isBefore(week.start())) {
                stillNew.add(dto);
            } else if (d.isAfter(week.end()) && !d.isAfter(comingSoonTo)) {
                comingSoon.add(dto);
            }
            // Older than still-new, or further out than coming-soon: dropped.
        }

        OttReleasesResponse response = new OttReleasesResponse();
        response.setWeekStart(week.start());
        response.setWeekEnd(week.end());
        response.setTotalThisWeek(thisWeek.size());
        response.setThisWeek(groupByPlatform(thisWeek));
        response.setStillNew(groupByPlatform(stillNew));
        response.setComingSoon(groupByPlatform(comingSoon));
        response.setTmdbLive(tmdbLive);
        response.setTmdbTitlesFound(tmdbTitlesFound);
        response.setSourcesNote(tmdbLive
                ? "Dates from TMDB digital releases plus a weekly check of 123Telugu, Hyderabad Mail and TeluguSwag. Dates can change — check the app before you plan a watch."
                : "Live TMDB check unavailable right now — showing the curated weekly list only. Dates can change — check the app before you plan a watch.");
        return response;
    }

    /**
     * One TMDB discover row -> a page entry, or empty when it has no
     * India flatrate streaming home (rent/buy-only titles are skipped:
     * the page lists premieres you can stream, and the platform must be
     * known — never guessed).
     *
     * <p>The OTT date is the INDIA digital (type 4) release date from
     * /movie/{id}/release_dates — NOT the discover row's release_date,
     * which is the PRIMARY (usually theatrical) date. A film that played
     * in theatres first and went digital this week carries an old primary
     * date; using it silently dropped exactly those premieres (the live
     * merge found 0 titles for that reason). When the digital date cannot
     * be determined, the title is skipped rather than dated wrong.</p>
     */
    private Optional<OttReleaseDto> toTmdbEntry(TmdbService.TmdbDiscoverItem item, WeekWindow week) {
        LocalDate ottDate = tmdbService.getIndiaDigitalReleaseDate(item.id);
        if (ottDate == null || ottDate.isBefore(week.start()) || ottDate.isAfter(week.end())) {
            return Optional.empty();
        }
        List<WatchProviderDto> providers = watchProviderService.getProvidersByTmdbId(item.id, "IN");
        String platform = firstFlatratePlatform(providers);
        if (platform == null) {
            return Optional.empty();
        }
        OttReleaseDto dto = new OttReleaseDto();
        dto.setTitle(item.title);
        dto.setPlatform(platform);
        dto.setOttReleaseDate(ottDate);
        dto.setOrigin("ORIGINAL");
        dto.setSource("TMDB");
        enrichFromCatalog(dto, item.id);
        if (dto.getPosterUrl() == null && item.posterPath != null && !item.posterPath.isBlank()) {
            dto.setPosterUrl(TMDB_POSTER_BASE + item.posterPath);
        }
        return Optional.of(dto);
    }

    /** First flatrate (streaming) provider, in page display order. */
    private String firstFlatratePlatform(List<WatchProviderDto> providers) {
        if (providers == null) {
            return null;
        }
        List<String> flatrate = providers.stream()
                .filter(p -> "STREAM".equalsIgnoreCase(p.getType()))
                .map(p -> canonicalPlatform(p.getProviderName()))
                .filter(Objects::nonNull)
                .toList();
        if (flatrate.isEmpty()) {
            return null;
        }
        return flatrate.stream()
                .sorted(Comparator.comparingInt(p -> {
                    int i = PLATFORM_ORDER.indexOf(p);
                    return i < 0 ? PLATFORM_ORDER.size() : i;
                }))
                .findFirst()
                .orElse(null);
    }

    /** TMDB provider name -> the display name the page uses. */
    static String canonicalPlatform(String providerName) {
        if (providerName == null || providerName.isBlank()) {
            return null;
        }
        String trimmed = providerName.trim();
        return PLATFORM_DISPLAY.getOrDefault(trimmed, trimmed);
    }

    /**
     * Attach catalog data (movie link, poster, genre, runtime, rating)
     * to an entry by title — exact match first, then a normalized-title
     * match. No match is fine: the entry still renders title-only.
     */
    private void enrichFromCatalog(OttReleaseDto dto, Integer tmdbId) {
        Optional<Movie> movie = Optional.empty();
        if (tmdbId != null) {
            movie = movieRepository.findByTmdbId(tmdbId);
        }
        if (movie.isEmpty()) {
            movie = movieRepository.findByTitle(dto.getTitle());
        }
        if (movie.isEmpty()) {
            String wanted = normalizeTitle(dto.getTitle());
            movie = movieRepository.findByTitleContainingIgnoreCase(dto.getTitle()).stream()
                    .filter(m -> normalizeTitle(m.getTitle()).equals(wanted))
                    .findFirst();
        }
        movie.ifPresent(m -> {
            dto.setMovieId(m.getId());
            dto.setPosterUrl(m.getPosterUrl());
            dto.setGenre(m.getGenre());
            dto.setRuntimeMinutes(m.getRuntimeMinutes());
            dto.setTmdbRating(m.getTmdbRating());
        });
    }

    /** Group entries by platform; groups in display order, entries newest first. */
    static List<OttReleasesResponse.PlatformGroup> groupByPlatform(List<OttReleaseDto> entries) {
        Map<String, List<OttReleaseDto>> byPlatform = new LinkedHashMap<>();
        for (OttReleaseDto dto : entries) {
            byPlatform.computeIfAbsent(dto.getPlatform(), k -> new ArrayList<>()).add(dto);
        }
        List<OttReleasesResponse.PlatformGroup> groups = byPlatform.entrySet().stream()
                .map(e -> {
                    List<OttReleaseDto> titles = new ArrayList<>(e.getValue());
                    titles.sort(Comparator.comparing(OttReleaseDto::getOttReleaseDate,
                                    Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(OttReleaseDto::getTitle, Comparator.nullsLast(String::compareToIgnoreCase)));
                    return new OttReleasesResponse.PlatformGroup(e.getKey(), titles);
                })
                .sorted(Comparator.comparingInt((OttReleasesResponse.PlatformGroup g) -> {
                    int i = PLATFORM_ORDER.indexOf(g.getPlatform());
                    return i < 0 ? PLATFORM_ORDER.size() : i;
                }).thenComparing(g -> g.getPlatform(), String::compareToIgnoreCase))
                .collect(Collectors.toList());
        return groups;
    }
}
