package com.mopo.service;

import com.mopo.dto.WatchProviderDto;
import com.mopo.dto.api.OttReleaseDto;
import com.mopo.dto.api.OttReleasesResponse;
import com.mopo.entity.Movie;
import com.mopo.entity.OttRelease;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.OttReleaseRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * OTT Releases service: week math, title normalization, platform
 * grouping, and the manual-vs-TMDB merge (manual wins, TMDB adds only
 * Telugu-original titles the curators missed).
 */
@ExtendWith(MockitoExtension.class)
class OttReleaseServiceTest {

    @Mock
    private OttReleaseRepository ottReleaseRepository;
    @Mock
    private MovieRepository movieRepository;
    @Mock
    private TmdbService tmdbService;
    @Mock
    private WatchProviderService watchProviderService;

    @Test
    void weekWindowStartsOnMonday() {
        // Sunday 6 Dec 2026 -> week Mon 30 Nov – Sun 6 Dec.
        OttReleaseService.WeekWindow w = OttReleaseService.weekWindow(LocalDate.of(2026, 12, 6));
        assertEquals(LocalDate.of(2026, 11, 30), w.start());
        assertEquals(LocalDate.of(2026, 12, 6), w.end());
        // Monday itself starts its own week.
        OttReleaseService.WeekWindow w2 = OttReleaseService.weekWindow(LocalDate.of(2026, 12, 7));
        assertEquals(LocalDate.of(2026, 12, 7), w2.start());
        assertEquals(LocalDate.of(2026, 12, 13), w2.end());
    }

    @Test
    void normalizeTitleStripsCaseAndPunctuation() {
        assertEquals("srimathi", OttReleaseService.normalizeTitle("Srimathi"));
        assertEquals("aadarshakutumbamhouseno47",
                OttReleaseService.normalizeTitle("Aadarsha Kutumbam House No: 47"));
        assertEquals("", OttReleaseService.normalizeTitle(null));
    }

    @Test
    void canonicalPlatformMapsTmdbNames() {
        assertEquals("SonyLIV", OttReleaseService.canonicalPlatform("Sony Liv"));
        assertEquals("Prime Video", OttReleaseService.canonicalPlatform("Amazon Prime Video"));
        assertEquals("Netflix", OttReleaseService.canonicalPlatform("Netflix"));
        assertNull(OttReleaseService.canonicalPlatform(null));
    }

    @Test
    void groupByPlatformOrdersByDisplayOrderThenName() {
        // Build entries directly: ZEE5 (unknown-order test), Netflix, and an
        // unlisted platform — groups must come out Netflix, ZEE5, then the
        // unlisted one alphabetically last.
        OttReleaseDto zee5 = entry("Srimathi", "ZEE5", LocalDate.of(2026, 12, 4));
        OttReleaseDto netflix = entry("Test Film", "Netflix", LocalDate.of(2026, 12, 3));
        OttReleaseDto other = entry("Other Film", "SomePlatform", LocalDate.of(2026, 12, 5));
        OttReleaseDto netflixOlder = entry("Older Film", "Netflix", LocalDate.of(2026, 12, 1));

        List<OttReleasesResponse.PlatformGroup> groups = OttReleaseService.groupByPlatform(
                List.of(zee5, other, netflixOlder, netflix));

        assertEquals(List.of("Netflix", "ZEE5", "SomePlatform"),
                groups.stream().map(OttReleasesResponse.PlatformGroup::getPlatform).toList());
        // Within a group, newest first.
        assertEquals(List.of("Test Film", "Older Film"),
                groups.get(0).getTitles().stream().map(t -> t.getTitle()).toList());
    }

    @Test
    void mergePrefersManualSkipsNonTeluguAndDedupes() {
        LocalDate monday = OttReleaseService.weekWindow(LocalDate.now(OttReleaseService.WEEK_ZONE)).start();
        LocalDate dec4 = monday.plusDays(4);
        LocalDate dec5 = monday.plusDays(5);

        OttRelease manual = new OttRelease("Srimathi", "ZEE5", dec4,
                OttRelease.Origin.ORIGINAL, OttRelease.Source.MANUAL);
        when(ottReleaseRepository.findAllByOrderByOttReleaseDateDesc()).thenReturn(List.of(manual));
        when(movieRepository.findByTitle(anyString())).thenReturn(Optional.empty());
        when(movieRepository.findByTitleContainingIgnoreCase(anyString())).thenReturn(List.of());
        when(movieRepository.findByTmdbId(anyInt())).thenReturn(Optional.empty());

        TmdbService.TmdbDiscoverItem dup = item(1, "Srimathi", "te", dec4);
        TmdbService.TmdbDiscoverItem fresh = item(2, "New Tel Title", "te", dec5);
        TmdbService.TmdbDiscoverItem hindi = item(3, "Hindi Dub Check", "hi", dec5);
        when(tmdbService.discoverDigitalReleases(any(), any()))
                .thenReturn(List.of(dup, fresh, hindi));

        WatchProviderDto netflix = new WatchProviderDto();
        netflix.setProviderName("Netflix");
        netflix.setType("STREAM");
        when(watchProviderService.getProvidersByTmdbId(eq(2), eq("IN"))).thenReturn(List.of(netflix));
        // The OTT date comes from the India digital release date, not the
        // discover row's primary date.
        when(tmdbService.getIndiaDigitalReleaseDate(eq(2))).thenReturn(dec5);

        OttReleaseService service = new OttReleaseService(
                ottReleaseRepository, movieRepository, tmdbService, watchProviderService);
        OttReleasesResponse response = service.getWeeklyReleases();

        assertTrue(response.isTmdbLive());
        assertEquals(1, response.getTmdbTitlesFound());
        assertEquals(2, response.getTotalThisWeek());
        // Manual Srimathi under ZEE5, TMDB title under Netflix — no duplicate.
        List<String> platforms = response.getThisWeek().stream()
                .map(OttReleasesResponse.PlatformGroup::getPlatform).toList();
        assertEquals(List.of("Netflix", "ZEE5"), platforms);
        List<String> titles = response.getThisWeek().stream()
                .flatMap(g -> g.getTitles().stream())
                .map(t -> t.getTitle()).toList();
        assertTrue(titles.contains("Srimathi"));
        assertTrue(titles.contains("New Tel Title"));
        assertFalse(titles.contains("Hindi Dub Check"));
        // The TMDB title came from TMDB, the manual one stayed MANUAL.
        String freshSource = response.getThisWeek().stream()
                .flatMap(g -> g.getTitles().stream())
                .filter(t -> t.getTitle().equals("New Tel Title"))
                .map(t -> t.getSource()).findFirst().orElseThrow();
        assertEquals("TMDB", freshSource);
    }

    @Test
    void tmdbMergeUsesIndiaDigitalDateNotPrimaryDate() {
        // The live merge found 0 titles because toTmdbEntry used the
        // discover row's PRIMARY (theatrical) date: a film that played in
        // theatres months ago and premieres digitally this week carries an
        // old primary date and was dropped. The India digital date must
        // win; a title with no India digital date is skipped, not dated
        // from its primary date.
        LocalDate monday = OttReleaseService.weekWindow(LocalDate.now(OttReleaseService.WEEK_ZONE)).start();
        LocalDate digitalDate = monday.plusDays(2);
        LocalDate theatricalDate = monday.minusMonths(3);

        when(ottReleaseRepository.findAllByOrderByOttReleaseDateDesc()).thenReturn(List.of());
        when(movieRepository.findByTitle(anyString())).thenReturn(Optional.empty());
        when(movieRepository.findByTitleContainingIgnoreCase(anyString())).thenReturn(List.of());
        when(movieRepository.findByTmdbId(anyInt())).thenReturn(Optional.empty());

        TmdbService.TmdbDiscoverItem theatricalThenDigital =
                item(10, "Theatrical Then Digital", "te", theatricalDate);
        TmdbService.TmdbDiscoverItem noDigitalDate =
                item(11, "No India Digital Date", "te", digitalDate);
        when(tmdbService.discoverDigitalReleases(any(), any()))
                .thenReturn(List.of(theatricalThenDigital, noDigitalDate));

        when(tmdbService.getIndiaDigitalReleaseDate(eq(10))).thenReturn(digitalDate);
        when(tmdbService.getIndiaDigitalReleaseDate(eq(11))).thenReturn(null);

        WatchProviderDto zee5 = new WatchProviderDto();
        zee5.setProviderName("ZEE5");
        zee5.setType("STREAM");
        when(watchProviderService.getProvidersByTmdbId(eq(10), eq("IN"))).thenReturn(List.of(zee5));

        OttReleaseService service = new OttReleaseService(
                ottReleaseRepository, movieRepository, tmdbService, watchProviderService);
        OttReleasesResponse response = service.getWeeklyReleases();

        assertTrue(response.isTmdbLive());
        assertEquals(1, response.getTmdbTitlesFound());
        assertEquals(1, response.getTotalThisWeek());
        OttReleaseDto merged = response.getThisWeek().get(0).getTitles().get(0);
        assertEquals("Theatrical Then Digital", merged.getTitle());
        // The entry is dated by its DIGITAL premiere, not its theatrical run.
        assertEquals(digitalDate, merged.getOttReleaseDate());
        assertEquals("TMDB", merged.getSource());
    }

    @Test
    void tmdbFailureFallsBackToCuratedList() {
        LocalDate monday = OttReleaseService.weekWindow(LocalDate.now(OttReleaseService.WEEK_ZONE)).start();
        OttRelease manual = new OttRelease("Srimathi", "ZEE5", monday.plusDays(4),
                OttRelease.Origin.ORIGINAL, OttRelease.Source.MANUAL);
        when(ottReleaseRepository.findAllByOrderByOttReleaseDateDesc()).thenReturn(List.of(manual));
        when(movieRepository.findByTitle(anyString())).thenReturn(Optional.empty());
        when(movieRepository.findByTitleContainingIgnoreCase(anyString())).thenReturn(List.of());
        when(tmdbService.discoverDigitalReleases(any(), any())).thenReturn(null);

        OttReleaseService service = new OttReleaseService(
                ottReleaseRepository, movieRepository, tmdbService, watchProviderService);
        OttReleasesResponse response = service.getWeeklyReleases();

        assertFalse(response.isTmdbLive());
        assertEquals(1, response.getTotalThisWeek());
    }

    // -- helpers -------------------------------------------------------

    private static OttReleaseDto entry(String title, String platform, LocalDate date) {
        OttReleaseDto dto = new OttReleaseDto();
        dto.setTitle(title);
        dto.setPlatform(platform);
        dto.setOttReleaseDate(date);
        return dto;
    }

    private static TmdbService.TmdbDiscoverItem item(int id, String title, String lang, LocalDate date) {
        TmdbService.TmdbDiscoverItem item = new TmdbService.TmdbDiscoverItem();
        item.id = id;
        item.title = title;
        item.originalLanguage = lang;
        item.releaseDate = date.toString();
        return item;
    }

}
