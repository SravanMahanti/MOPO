package com.mopo.service;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.LeakFindingStatus;
import com.mopo.entity.LeakSource;
import com.mopo.entity.MonitoredSource;
import com.mopo.entity.PiracyAlert;
import com.mopo.entity.User;
import com.mopo.entity.WatchedFilm;
import com.mopo.repository.LeakFindingRepository;
import com.mopo.repository.MonitoredSourceRepository;
import com.mopo.repository.PiracyAlertRepository;
import com.mopo.repository.WatchedFilmRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.net.URI;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * PiracyWatch v1 — film registration, web monitoring via the existing SerpAPI
 * integration, manual leak reports, review workflow, and high-confidence alerts.
 *
 * <p>What this is: a per-film watchlist. The owner registers a film
 * (title + alternate titles + identifiers), a manual or scheduled re-check
 * searches the web for the title plus leak keywords, new URLs are recorded
 * as findings with a heuristic confidence score, and one alert is raised per
 * new high-confidence finding. Findings are deduplicated by normalised URL
 * per film, and re-checks are rate-limited per film.</p>
 *
 * <p>What this is not: proof of infringement. The confidence score is a
 * keyword heuristic, not an AI verdict — a human must review each finding
 * (CONFIRMED / FALSE_POSITIVE / REMOVED) before any takedown is generated.
 * Telegram channels configured as sources are stored but not read in v1:
 * no Telegram credential exists (see {@link TelegramSource}).</p>
 */
@Service
public class PiracyWatchService {

    private static final Logger log = LoggerFactory.getLogger(PiracyWatchService.class);

    /** Leak keywords appended to the film title in the web search. */
    static final String[] LEAK_KEYWORDS = {"watch online", "download", "Telegram", "HD print"};

    /** Title + this many alternate titles are searched per re-check (SerpAPI call budget). */
    private static final int MAX_TITLES_PER_SCAN = 4;

    /** Domains that are legitimate by definition — never recorded as findings. */
    static final Set<String> LEGITIMATE_DOMAINS = Set.of(
            "imdb.com", "wikipedia.org", "youtube.com", "youtu.be", "netflix.com",
            "amazon.com", "primevideo.com", "rottentomatoes.com", "metacritic.com",
            "letterboxd.com", "themoviedb.org", "justwatch.com", "disneyplus.com",
            "hotstar.com", "sonyliv.com", "zee5.com", "apple.com", "play.google.com",
            "facebook.com", "instagram.com", "twitter.com", "x.com", "reddit.com",
            "google.com");

    private final WatchedFilmRepository filmRepository;
    private final MonitoredSourceRepository sourceRepository;
    private final LeakFindingRepository findingRepository;
    private final PiracyAlertRepository alertRepository;
    private final SerpApiService serpApiService;
    private final TelegramSource telegramSource;
    private final LeakAlertSender alertSender;
    private final int minScanIntervalMinutes;
    private final double highConfidenceThreshold;

    public PiracyWatchService(
            WatchedFilmRepository filmRepository,
            MonitoredSourceRepository sourceRepository,
            LeakFindingRepository findingRepository,
            PiracyAlertRepository alertRepository,
            SerpApiService serpApiService,
            TelegramSource telegramSource,
            LeakAlertSender alertSender,
            @Value("${mopo.piracy-watch.min-scan-interval-minutes:15}") int minScanIntervalMinutes,
            @Value("${mopo.piracy-watch.high-confidence-threshold:0.7}") double highConfidenceThreshold) {
        this.filmRepository = filmRepository;
        this.sourceRepository = sourceRepository;
        this.findingRepository = findingRepository;
        this.alertRepository = alertRepository;
        this.serpApiService = serpApiService;
        this.telegramSource = telegramSource;
        this.alertSender = alertSender;
        this.minScanIntervalMinutes = minScanIntervalMinutes;
        this.highConfidenceThreshold = highConfidenceThreshold;
    }

    // ------------------------------------------------------------------
    // Film registration / listing
    // ------------------------------------------------------------------

    public record RegisterFilmRequest(
            String title,
            List<String> alternateTitles,
            String language,
            LocalDate releaseDate,
            Integer runtimeMinutes,
            Integer tmdbId,
            String imdbId) {
    }

    @Transactional
    public WatchedFilm registerFilm(User owner, RegisterFilmRequest request) {
        if (request == null || request.title() == null || request.title().isBlank()) {
            throw new IllegalArgumentException("Film title is required");
        }
        String title = request.title().trim();
        if (filmRepository.existsByOwnerAndTitleIgnoreCase(owner, title)) {
            throw new IllegalArgumentException("Film '" + title + "' is already being watched");
        }

        WatchedFilm film = new WatchedFilm();
        film.setOwner(owner);
        film.setTitle(title);
        List<String> alts = new ArrayList<>();
        if (request.alternateTitles() != null) {
            for (String alt : request.alternateTitles()) {
                if (alt != null && !alt.isBlank() && !alt.trim().equalsIgnoreCase(title)) {
                    alts.add(alt.trim());
                }
            }
        }
        film.setAlternateTitles(alts);
        film.setLanguage(request.language());
        film.setReleaseDate(request.releaseDate());
        film.setRuntimeMinutes(request.runtimeMinutes());
        film.setTmdbId(request.tmdbId());
        film.setImdbId(request.imdbId());
        film.setActive(true);
        film = filmRepository.save(film);

        // Default source: web search on the film title.
        sourceRepository.save(new MonitoredSource(film, MonitoredSource.SourceType.WEB_SEARCH, title));
        log.info("Registered film '{}' for piracy monitoring (owner {})", title, owner.getEmail());
        return film;
    }

    @Transactional(readOnly = true)
    public List<WatchedFilm> listFilms(User owner) {
        return filmRepository.findByOwnerOrderByCreatedAtDesc(owner);
    }

    @Transactional(readOnly = true)
    public Optional<WatchedFilm> getFilm(User owner, Long filmId) {
        return filmRepository.findByIdAndOwner(filmId, owner);
    }

    @Transactional(readOnly = true)
    public WatchedFilm requireFilm(User owner, Long filmId) {
        return getFilm(owner, filmId)
                .orElseThrow(() -> new IllegalArgumentException("Watched film not found"));
    }

    // ------------------------------------------------------------------
    // Monitored sources
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<MonitoredSource> listSources(User owner, Long filmId) {
        WatchedFilm film = requireFilm(owner, filmId);
        return sourceRepository.findByFilmOrderByCreatedAtAsc(film);
    }

    @Transactional
    public MonitoredSource addMonitoredSource(User owner, Long filmId,
                                              MonitoredSource.SourceType type, String identifier) {
        WatchedFilm film = requireFilm(owner, filmId);
        if (type == null || identifier == null || identifier.isBlank()) {
            throw new IllegalArgumentException("Source type and identifier are required");
        }
        String id = identifier.trim();
        if (type == MonitoredSource.SourceType.TELEGRAM_CHANNEL) {
            if (!PublicTelegramChannelWatcher.isPublicChannelUrl(id)) {
                throw new IllegalArgumentException(
                        "Telegram source must be a public channel URL like https://t.me/channelname");
            }
        }
        if (sourceRepository.existsByFilmAndSourceTypeAndIdentifier(film, type, id)) {
            throw new IllegalArgumentException("This source is already monitored for the film");
        }
        return sourceRepository.save(new MonitoredSource(film, type, id));
    }

    // ------------------------------------------------------------------
    // Findings
    // ------------------------------------------------------------------

    @Transactional(readOnly = true)
    public List<LeakFinding> listFindings(User owner, Long filmId) {
        WatchedFilm film = requireFilm(owner, filmId);
        return findingRepository.findByFilmOrderByDetectedAtDesc(film);
    }

    public record ManualFindingRequest(String sourceUrl, String title, String snippet, Double confidence) {
    }

    /**
     * Record a leak the owner found themselves (e.g. a link forwarded by
     * someone, or spotted in a channel). Idempotent on normalised URL: if
     * the URL is already recorded for this film, the existing finding is
     * returned instead of creating a duplicate.
     */
    @Transactional
    public LeakFinding recordManualFinding(User owner, Long filmId, ManualFindingRequest request) {
        WatchedFilm film = requireFilm(owner, filmId);
        if (request == null || request.sourceUrl() == null || request.sourceUrl().isBlank()) {
            throw new IllegalArgumentException("Source URL is required");
        }
        String url = normalizeUrl(request.sourceUrl());
        if (!url.startsWith("http://") && !url.startsWith("https://")) {
            throw new IllegalArgumentException("Source URL must start with http:// or https://");
        }
        Optional<LeakFinding> existing = findingRepository.findByFilmOrderByDetectedAtDesc(film).stream()
                .filter(f -> normalizeUrl(f.getSourceUrl()).equals(url))
                .findFirst();
        if (existing.isPresent()) {
            return existing.get();
        }

        LeakFinding finding = new LeakFinding();
        finding.setFilm(film);
        finding.setSource(LeakSource.MANUAL_ENTRY);
        finding.setSourceUrl(url);
        finding.setSourceName(extractHost(url));
        finding.setTitle(request.title());
        finding.setSnippet(request.snippet());
        double confidence = request.confidence() != null ? request.confidence() : 0.5;
        finding.setConfidence(Math.max(0.0, Math.min(1.0, confidence)));
        finding.setStatus(LeakFindingStatus.NEW);
        finding.setDetectedAt(LocalDateTime.now());
        finding = findingRepository.save(finding);
        maybeAlert(owner, film, finding);
        return finding;
    }

    @Transactional
    public LeakFinding markFinding(User owner, Long findingId, LeakFindingStatus status) {
        if (status == null) {
            throw new IllegalArgumentException("Status is required");
        }
        LeakFinding finding = findingRepository.findById(findingId)
                .orElseThrow(() -> new IllegalArgumentException("Finding not found"));
        if (!finding.getFilm().getOwner().getId().equals(owner.getId())) {
            throw new IllegalArgumentException("Finding not found");
        }
        finding.setStatus(status);
        finding.setReviewedAt(LocalDateTime.now());
        return findingRepository.save(finding);
    }

    @Transactional(readOnly = true)
    public List<PiracyAlert> listAlerts(User owner) {
        return alertRepository.findByUserOrderBySentAtDesc(owner);
    }

    // ------------------------------------------------------------------
    // Re-check (web scan + Telegram source status)
    // ------------------------------------------------------------------

    public record RecheckResult(
            Long filmId,
            LocalDateTime checkedAt,
            int webResultsSeen,
            int findingsCreated,
            int alertsRaised,
            List<String> telegramNotes,
            boolean serpApiConfigured) {
    }

    /**
     * Manually trigger a re-check of one film. Rate-limited per film
     * ({@code mopo.piracy-watch.min-scan-interval-minutes}, default 15):
     * a second call inside the window throws {@link IllegalStateException}
     * (the controller maps it to 429) so a SerpAPI quota cannot be burned
     * by repeated clicks.
     */
    @Transactional
    public RecheckResult recheckFilm(User owner, Long filmId) {
        WatchedFilm film = requireFilm(owner, filmId);
        if (!film.isActive()) {
            throw new IllegalStateException("Film monitoring is disabled for '" + film.getTitle() + "'");
        }
        if (film.getLastCheckedAt() != null) {
            long minutesSince = Duration.between(film.getLastCheckedAt(), LocalDateTime.now()).toMinutes();
            if (minutesSince < minScanIntervalMinutes) {
                throw new IllegalStateException("Film was checked " + minutesSince + " minute(s) ago; "
                        + "please wait " + (minScanIntervalMinutes - minutesSince)
                        + " more minute(s) before re-checking");
            }
        }

        LocalDateTime checkedAt = LocalDateTime.now();
        List<String> telegramNotes = new ArrayList<>();
        int webResultsSeen = 0;
        int findingsCreated = 0;
        int alertsRaised = 0;

        List<MonitoredSource> sources = sourceRepository.findByFilmAndEnabledTrue(film);
        for (MonitoredSource source : sources) {
            if (source.getSourceType() == MonitoredSource.SourceType.TELEGRAM_CHANNEL) {
                TelegramSource.ChannelCheckResult check =
                        telegramSource.checkPublicChannel(source.getIdentifier());
                telegramNotes.add(check.detail());
                continue;
            }
            // WEB_SEARCH: title + alternate titles, each with the leak keywords.
            List<String> titles = new ArrayList<>();
            titles.add(film.getTitle());
            film.getAlternateTitles().stream()
                    .limit(MAX_TITLES_PER_SCAN - 1)
                    .forEach(titles::add);

            Set<String> seenThisScan = new HashSet<>();
            for (String title : titles) {
                List<SerpApiService.SearchResult> results =
                        serpApiService.searchForPiracy(title, null, LEAK_KEYWORDS);
                for (SerpApiService.SearchResult result : results) {
                    webResultsSeen++;
                    String url = normalizeUrl(result.getLink());
                    if (url.isBlank() || !seenThisScan.add(url)) {
                        continue;
                    }
                    if (isLegitimateDomain(url)) {
                        continue;
                    }
                    if (findingRepository.existsByFilmAndSourceUrl(film, url)) {
                        continue;
                    }
                    LeakFinding finding = new LeakFinding();
                    finding.setFilm(film);
                    finding.setSource(LeakSource.WEB_SEARCH);
                    finding.setSourceUrl(url);
                    finding.setSourceName(result.extractDomain());
                    finding.setTitle(result.getTitle());
                    finding.setSnippet(result.getSnippet());
                    finding.setConfidence(scoreConfidence(url, result.getTitle(), result.getSnippet()));
                    finding.setStatus(LeakFindingStatus.NEW);
                    finding.setDetectedAt(LocalDateTime.now());
                    finding = findingRepository.save(finding);
                    findingsCreated++;
                    if (maybeAlert(owner, film, finding)) {
                        alertsRaised++;
                    }
                }
            }
            source.setLastCheckedAt(checkedAt);
            sourceRepository.save(source);
        }

        film.setLastCheckedAt(checkedAt);
        filmRepository.save(film);
        log.info("PiracyWatch re-check for '{}': {} web results, {} new findings, {} alerts",
                film.getTitle(), webResultsSeen, findingsCreated, alertsRaised);
        return new RecheckResult(film.getId(), checkedAt, webResultsSeen,
                findingsCreated, alertsRaised, telegramNotes, serpApiService.isConfigured());
    }

    // ------------------------------------------------------------------
    // Helpers
    // ------------------------------------------------------------------

    /** One alert per finding, only for new high-confidence findings. */
    private boolean maybeAlert(User owner, WatchedFilm film, LeakFinding finding) {
        if (finding.getConfidence() == null || finding.getConfidence() < highConfidenceThreshold) {
            return false;
        }
        if (alertRepository.existsByFinding(finding)) {
            return false;
        }
        PiracyAlert alert = new PiracyAlert();
        alert.setFinding(finding);
        alert.setUser(owner);
        alert.setChannel("EMAIL_STUB");
        alert.setMessage("High-confidence leak found for '" + film.getTitle() + "': "
                + finding.getSourceUrl() + " (confidence " + finding.getConfidence() + ")");
        alert.setSentAt(LocalDateTime.now());
        alertRepository.save(alert);
        try {
            alertSender.sendHighConfidenceAlert(owner, film, finding);
        } catch (Exception e) {
            // The durable PiracyAlert row already exists; a sender failure
            // must not fail the scan or the finding.
            log.warn("Leak alert sender failed for finding {}: {}", finding.getId(), e.getMessage());
        }
        return true;
    }

    /**
     * Heuristic 0.0–1.0 score from the search-result signals. This is a
     * keyword heuristic, not an AI verdict: Telegram links and
     * download/watch/leak wording raise the score; it is capped at 0.95
     * because a search snippet alone can never prove infringement.
     */
    static double scoreConfidence(String url, String title, String snippet) {
        double score = 0.30;
        String haystack = ((title != null ? title : "") + " " + (snippet != null ? snippet : ""))
                .toLowerCase();
        String lowerUrl = url != null ? url.toLowerCase() : "";
        if (lowerUrl.contains("t.me") || haystack.contains("telegram")) {
            score += 0.35;
        }
        if (haystack.contains("download")) {
            score += 0.15;
        }
        if (haystack.contains("watch online") || haystack.contains("watch free")) {
            score += 0.15;
        }
        if (haystack.contains("leaked") || haystack.contains("leak")
                || haystack.contains("cam print") || haystack.contains("hd print")
                || haystack.contains("hdrip") || haystack.contains("camrip")) {
            score += 0.20;
        }
        if (haystack.contains("full movie")) {
            score += 0.05;
        }
        return Math.min(0.95, score);
    }

    static boolean isLegitimateDomain(String url) {
        String host = extractHost(url);
        if (host.isBlank()) {
            return true;
        }
        for (String legit : LEGITIMATE_DOMAINS) {
            if (host.equals(legit) || host.endsWith("." + legit)) {
                return true;
            }
        }
        return false;
    }

    /** Lower-case, no trailing slash — the canonical form used for dedupe. */
    static String normalizeUrl(String url) {
        if (url == null) {
            return "";
        }
        String normalized = url.trim().toLowerCase();
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }

    static String extractHost(String url) {
        try {
            String host = URI.create(url).getHost();
            if (host == null) {
                return "";
            }
            return host.toLowerCase().replaceFirst("^www\\.", "");
        } catch (Exception e) {
            return "";
        }
    }

    /** Summary counts for a film, for the watch page. */
    @Transactional(readOnly = true)
    public Map<String, Object> filmSummary(User owner, Long filmId) {
        WatchedFilm film = requireFilm(owner, filmId);
        Map<String, Object> summary = new LinkedHashMap<>();
        summary.put("filmId", film.getId());
        summary.put("title", film.getTitle());
        summary.put("totalFindings", findingRepository.findByFilmOrderByDetectedAtDesc(film).size());
        summary.put("newFindings", findingRepository.countByFilmAndStatus(film, LeakFindingStatus.NEW));
        summary.put("confirmedFindings", findingRepository.countByFilmAndStatus(film, LeakFindingStatus.CONFIRMED));
        summary.put("falsePositives", findingRepository.countByFilmAndStatus(film, LeakFindingStatus.FALSE_POSITIVE));
        summary.put("removedFindings", findingRepository.countByFilmAndStatus(film, LeakFindingStatus.REMOVED));
        summary.put("lastCheckedAt", film.getLastCheckedAt());
        summary.put("serpApiConfigured", serpApiService.isConfigured());
        return summary;
    }
}
