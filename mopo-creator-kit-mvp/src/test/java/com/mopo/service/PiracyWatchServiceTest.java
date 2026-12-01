package com.mopo.service;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.LeakFindingStatus;
import com.mopo.entity.LeakSource;
import com.mopo.entity.MonitoredSource;
import com.mopo.entity.PiracyAlert;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.entity.WatchedFilm;
import com.mopo.repository.LeakFindingRepository;
import com.mopo.repository.MonitoredSourceRepository;
import com.mopo.repository.PiracyAlertRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.WatchedFilmRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * PiracyWatch v1 (Phase 2): film registration, web re-check with the SerpAPI
 * port mocked, dedupe, rate limiting, manual reports, review workflow,
 * Telegram source validation, and one-alert-per-finding. No live SerpAPI,
 * Telegram, or mail calls are made.
 */
@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PiracyWatchServiceTest {

    @Autowired
    private PiracyWatchService watchService;

    @Autowired
    private WatchedFilmRepository filmRepository;

    @Autowired
    private MonitoredSourceRepository sourceRepository;

    @Autowired
    private LeakFindingRepository findingRepository;

    @Autowired
    private PiracyAlertRepository alertRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @MockBean
    private SerpApiService serpApiService;

    @MockBean
    private LeakAlertSender alertSender;

    private User owner;
    private User otherUser;

    @BeforeEach
    void setUp() {
        alertRepository.deleteAll();
        findingRepository.deleteAll();
        sourceRepository.deleteAll();
        filmRepository.deleteAll();
        userRepository.deleteAll();

        owner = userRepository.save(new User("Watch Owner", "watch-owner@mopo.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Watch Inc"));
        otherUser = userRepository.save(new User("Other Owner", "watch-other@mopo.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Inc"));
    }

    private WatchedFilm registerFilm() {
        return watchService.registerFilm(owner, new PiracyWatchService.RegisterFilmRequest(
                "Test Film", List.of("Test Film Telugu"), "Telugu",
                LocalDate.of(2026, 12, 25), 150, 12345, "tt1234567"));
    }

    private static SerpApiService.SearchResult result(String link, String title, String snippet) {
        SerpApiService.SearchResult sr = new SerpApiService.SearchResult();
        sr.setLink(link);
        sr.setTitle(title);
        sr.setSnippet(snippet);
        sr.setDisplayedLink(link);
        return sr;
    }

    // ------------------------------------------------------------------
    // Registration
    // ------------------------------------------------------------------

    @Test
    void registerFilmCreatesFilmAndDefaultWebSource() {
        WatchedFilm film = registerFilm();

        assertNotNull(film.getId());
        assertEquals("Test Film", film.getTitle());
        assertEquals(List.of("Test Film Telugu"), film.getAlternateTitles());
        assertTrue(film.isActive());

        List<MonitoredSource> sources = sourceRepository.findByFilmOrderByCreatedAtAsc(film);
        assertEquals(1, sources.size());
        assertEquals(MonitoredSource.SourceType.WEB_SEARCH, sources.get(0).getSourceType());
    }

    @Test
    void registerDuplicateTitleForSameOwnerRejected() {
        registerFilm();
        assertThrows(IllegalArgumentException.class, () ->
                watchService.registerFilm(owner, new PiracyWatchService.RegisterFilmRequest(
                        "test film", null, null, null, null, null, null)));
    }

    @Test
    void registerBlankTitleRejected() {
        assertThrows(IllegalArgumentException.class, () ->
                watchService.registerFilm(owner, new PiracyWatchService.RegisterFilmRequest(
                        "   ", null, null, null, null, null, null)));
    }

    @Test
    void filmsAreScopedToOwner() {
        registerFilm();
        assertEquals(1, watchService.listFilms(owner).size());
        assertEquals(0, watchService.listFilms(otherUser).size());
        assertTrue(watchService.getFilm(otherUser, registerFilmId()).isEmpty());
    }

    private Long registerFilmId() {
        return filmRepository.findByOwnerOrderByCreatedAtDesc(owner).get(0).getId();
    }

    // ------------------------------------------------------------------
    // Re-check: web scan, dedupe, legit domains, alerts, rate limit
    // ------------------------------------------------------------------

    @Test
    void recheckCreatesFindingsSkipsLegitDomainsAndAlertsOnceForHighConfidence() {
        WatchedFilm film = registerFilm();
        when(serpApiService.searchForPiracy(anyString(), isNull(), any(String[].class)))
                .thenReturn(List.of(
                        result("https://t.me/leakchannel/123", "Test Film Full Movie Download HD",
                                "watch online free download"),
                        result("https://t.me/leakchannel/123/", "Test Film Full Movie Download HD",
                                "watch online free download"),
                        result("https://example-leaks.com/test-film-hd-print", "Test Film HD Print",
                                "leaked HD print download"),
                        result("https://www.imdb.com/title/tt1234567", "Test Film (2026)",
                                "official page")));

        PiracyWatchService.RecheckResult result = watchService.recheckFilm(owner, film.getId());

        // 4 results per title x 2 titles (title + 1 alt) = 8 seen; the t.me
        // duplicate (trailing slash) dedupes in-batch; IMDb is skipped.
        assertEquals(8, result.webResultsSeen());
        assertEquals(2, result.findingsCreated());
        assertEquals(1, result.alertsRaised());
        assertFalse(result.serpApiConfigured());

        List<LeakFinding> findings = watchService.listFindings(owner, film.getId());
        assertEquals(2, findings.size());
        LeakFinding telegramFinding = findings.stream()
                .filter(f -> f.getSourceUrl().contains("t.me"))
                .findFirst().orElseThrow();
        assertEquals(LeakSource.WEB_SEARCH, telegramFinding.getSource());
        assertEquals(LeakFindingStatus.NEW, telegramFinding.getStatus());
        assertTrue(telegramFinding.getConfidence() >= 0.7);

        // Exactly one alert row and one sender call for the high-confidence finding.
        assertEquals(1, alertRepository.findByUserOrderBySentAtDesc(owner).size());
        verify(alertSender, times(1)).sendHighConfidenceAlert(any(), any(), any());

        // Film + web source now carry a last-checked timestamp.
        assertNotNull(filmRepository.findById(film.getId()).orElseThrow().getLastCheckedAt());
    }

    @Test
    void recheckIsRateLimitedPerFilm() {
        WatchedFilm film = registerFilm();
        when(serpApiService.searchForPiracy(anyString(), isNull(), any(String[].class)))
                .thenReturn(List.of());
        watchService.recheckFilm(owner, film.getId());

        IllegalStateException e = assertThrows(IllegalStateException.class,
                () -> watchService.recheckFilm(owner, film.getId()));
        assertTrue(e.getMessage().contains("minute"));
    }

    @Test
    void recheckWithSerpApiUnconfiguredCreatesNoFindings() {
        WatchedFilm film = registerFilm();
        when(serpApiService.searchForPiracy(anyString(), isNull(), any(String[].class)))
                .thenReturn(List.of());

        PiracyWatchService.RecheckResult result = watchService.recheckFilm(owner, film.getId());

        assertEquals(0, result.findingsCreated());
        assertEquals(0, watchService.listFindings(owner, film.getId()).size());
    }

    @Test
    void telegramSourceIsNotedButNeverCheckedLive() {
        WatchedFilm film = registerFilm();
        watchService.addMonitoredSource(owner, film.getId(),
                MonitoredSource.SourceType.TELEGRAM_CHANNEL, "https://t.me/testfilmleaks");
        when(serpApiService.searchForPiracy(anyString(), isNull(), any(String[].class)))
                .thenReturn(List.of());

        PiracyWatchService.RecheckResult result = watchService.recheckFilm(owner, film.getId());

        assertEquals(1, result.telegramNotes().size());
        assertTrue(result.telegramNotes().get(0).contains("no Telegram API credential"));
        assertEquals(0, result.findingsCreated());
    }

    // ------------------------------------------------------------------
    // Manual findings + review workflow
    // ------------------------------------------------------------------

    @Test
    void manualFindingIsIdempotentOnUrlAndAlertsWhenHighConfidence() {
        WatchedFilm film = registerFilm();
        PiracyWatchService.ManualFindingRequest request =
                new PiracyWatchService.ManualFindingRequest(
                        "https://t.me/somechannel/9", "Test Film leaked", "forwarded link", 0.9);

        LeakFinding first = watchService.recordManualFinding(owner, film.getId(), request);
        LeakFinding second = watchService.recordManualFinding(owner, film.getId(),
                new PiracyWatchService.ManualFindingRequest(
                        "https://t.me/somechannel/9/", "Test Film leaked", "forwarded link", 0.9));

        assertEquals(first.getId(), second.getId());
        assertEquals(LeakSource.MANUAL_ENTRY, first.getSource());
        assertEquals(LeakFindingStatus.NEW, first.getStatus());
        assertEquals(1, watchService.listFindings(owner, film.getId()).size());
        assertEquals(1, alertRepository.findByUserOrderBySentAtDesc(owner).size());
        verify(alertSender, times(1)).sendHighConfidenceAlert(any(), any(), any());
    }

    @Test
    void manualFindingWithBadUrlRejected() {
        WatchedFilm film = registerFilm();
        assertThrows(IllegalArgumentException.class, () ->
                watchService.recordManualFinding(owner, film.getId(),
                        new PiracyWatchService.ManualFindingRequest(
                                "not-a-url", "x", "y", 0.5)));
    }

    @Test
    void markFindingTransitionsStatusAndSetsReviewedAt() {
        WatchedFilm film = registerFilm();
        LeakFinding finding = watchService.recordManualFinding(owner, film.getId(),
                new PiracyWatchService.ManualFindingRequest(
                        "https://example.com/leak", "leak", "", 0.4));

        LeakFinding marked = watchService.markFinding(owner, finding.getId(), LeakFindingStatus.CONFIRMED);
        assertEquals(LeakFindingStatus.CONFIRMED, marked.getStatus());
        assertNotNull(marked.getReviewedAt());

        LeakFinding falsePositive = watchService.markFinding(owner, finding.getId(),
                LeakFindingStatus.FALSE_POSITIVE);
        assertEquals(LeakFindingStatus.FALSE_POSITIVE, falsePositive.getStatus());
    }

    @Test
    void markFindingOfAnotherOwnersFilmIsNotFound() {
        WatchedFilm film = registerFilm();
        LeakFinding finding = watchService.recordManualFinding(owner, film.getId(),
                new PiracyWatchService.ManualFindingRequest(
                        "https://example.com/leak", "leak", "", 0.4));

        assertThrows(IllegalArgumentException.class, () ->
                watchService.markFinding(otherUser, finding.getId(), LeakFindingStatus.CONFIRMED));
    }

    // ------------------------------------------------------------------
    // Monitored sources
    // ------------------------------------------------------------------

    @Test
    void addTelegramSourceRequiresPublicChannelUrl() {
        WatchedFilm film = registerFilm();
        assertThrows(IllegalArgumentException.class, () ->
                watchService.addMonitoredSource(owner, film.getId(),
                        MonitoredSource.SourceType.TELEGRAM_CHANNEL, "https://example.com/not-telegram"));
        assertThrows(IllegalArgumentException.class, () ->
                watchService.addMonitoredSource(owner, film.getId(),
                        MonitoredSource.SourceType.TELEGRAM_CHANNEL, "https://t.me/joinchat/abc123"));

        MonitoredSource source = watchService.addMonitoredSource(owner, film.getId(),
                MonitoredSource.SourceType.TELEGRAM_CHANNEL, "https://t.me/testfilmleaks");
        assertEquals("https://t.me/testfilmleaks", source.getIdentifier());

        assertThrows(IllegalArgumentException.class, () ->
                watchService.addMonitoredSource(owner, film.getId(),
                        MonitoredSource.SourceType.TELEGRAM_CHANNEL, "https://t.me/testfilmleaks"));
    }

    // ------------------------------------------------------------------
    // Confidence heuristic
    // ------------------------------------------------------------------

    @Test
    void confidenceScoresTelegramAndLeakSignalsHighPlainResultsLow() {
        assertTrue(PiracyWatchService.scoreConfidence(
                "https://t.me/x/1", "Film Full Movie Download HD", "watch online free") >= 0.7);
        assertEquals(0.30, PiracyWatchService.scoreConfidence(
                "https://example.com/page", "Film review", "a nice film"), 0.001);
        assertEquals(0.65, PiracyWatchService.scoreConfidence(
                "https://example.com/leak", "Film HD Print", "leaked cam print download"), 0.001);
        assertTrue(PiracyWatchService.isLegitimateDomain("https://www.imdb.com/title/tt1"));
        assertFalse(PiracyWatchService.isLegitimateDomain("https://example-leaks.com/film"));
        assertEquals("https://t.me/x/1", PiracyWatchService.normalizeUrl("HTTPS://T.ME/x/1/"));
    }

    @Test
    void filmSummaryCountsFindingsByStatus() {
        WatchedFilm film = registerFilm();
        LeakFinding f1 = watchService.recordManualFinding(owner, film.getId(),
                new PiracyWatchService.ManualFindingRequest("https://a.com/1", "l1", "", 0.4));
        watchService.recordManualFinding(owner, film.getId(),
                new PiracyWatchService.ManualFindingRequest("https://a.com/2", "l2", "", 0.4));
        watchService.markFinding(owner, f1.getId(), LeakFindingStatus.CONFIRMED);

        var summary = watchService.filmSummary(owner, film.getId());
        assertEquals(2, summary.get("totalFindings"));
        assertEquals(1L, summary.get("newFindings"));
        assertEquals(1L, summary.get("confirmedFindings"));
    }
}
