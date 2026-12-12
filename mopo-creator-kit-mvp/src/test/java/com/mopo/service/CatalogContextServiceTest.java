package com.mopo.service;

import com.mopo.entity.FanFavorite;
import com.mopo.entity.FanWatchlist;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieReview;
import com.mopo.repository.CatalogContextRepository;
import com.mopo.repository.FanFavoriteRepository;
import com.mopo.repository.FanWatchlistRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.MovieReviewRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * Grounding layer tests (Dec 11, 2026): licensing segregation, taste profile,
 * pgvector retrieval with keyword fallback, tier filtering, and the embedding
 * job's hash-skip / dry-run / guardrails. The vector query layer is mocked —
 * no local pgvector in this environment (see report for the unverified gap).
 */
class CatalogContextServiceTest {

    private CatalogContextRepository catalogRepo;
    private MovieRepository movieRepo;
    private FanFavoriteRepository favoriteRepo;
    private FanWatchlistRepository watchlistRepo;
    private MovieReviewRepository reviewRepo;
    private EmbeddingProvider embeddingProvider;
    private CatalogContextService service;

    @BeforeEach
    void setUp() {
        catalogRepo = mock(CatalogContextRepository.class);
        movieRepo = mock(MovieRepository.class);
        favoriteRepo = mock(FanFavoriteRepository.class);
        watchlistRepo = mock(FanWatchlistRepository.class);
        reviewRepo = mock(MovieReviewRepository.class);
        embeddingProvider = mock(EmbeddingProvider.class);
        when(embeddingProvider.model()).thenReturn("test-embed-model");
        when(embeddingProvider.modelVersion()).thenReturn("test-embed-model-v1");
        when(embeddingProvider.dimension()).thenReturn(3);
        when(embeddingProvider.isAvailable()).thenReturn(false);
        when(favoriteRepo.findByUserIdOrderByFavoritedAtDesc(anyLong())).thenReturn(List.of());
        when(watchlistRepo.findByUserIdOrderByAddedAtDesc(anyLong())).thenReturn(List.of());
        when(reviewRepo.findByUserIdOrderByCreatedAtDesc(anyLong())).thenReturn(List.of());
        service = new CatalogContextService(catalogRepo, movieRepo, favoriteRepo,
                watchlistRepo, reviewRepo, embeddingProvider);
        ReflectionTestUtils.setField(service, "embeddingsMaxPerRun", 100);
    }

    private Movie movie(long id, String title, int year) {
        Movie m = new Movie();
        m.setId(id);
        m.setTitle(title);
        m.setReleaseDate(LocalDate.of(year, 1, 1));
        return m;
    }

    private Object[] candidateRow(long id, String title, int year, String context, String license) {
        return new Object[]{id, title, LocalDate.of(year, 1, 1), context, license};
    }

    // ─── contextForMovie / licensing ───

    @Test
    void contextForMovieReturnsCc0Context() {
        when(catalogRepo.findContextByMovieId(1L)).thenReturn(List.<Object[]>of(
                new Object[]{"Telugu film directed by X (Wikidata).", "CC0", "context_only"}));
        assertTrue(service.contextForMovie(movie(1, "Old Film", 1975)).contains("Wikidata"));
    }

    @Test
    void contextForMovieRefusesNonAiSafeLicense() {
        // Defense in depth: if a pipeline ever stamps TMDB text into
        // context_text, it must never reach a prompt.
        when(catalogRepo.findContextByMovieId(1L)).thenReturn(List.<Object[]>of(
                new Object[]{"TMDB overview text", "TMDB", "display"}));
        assertEquals("", service.contextForMovie(movie(1, "Film", 2020)));
    }

    @Test
    void contextForMovieEmptyWhenColumnsAbsent() {
        when(catalogRepo.findContextByMovieId(1L))
                .thenThrow(new RuntimeException("column context_text does not exist"));
        assertEquals("", service.contextForMovie(movie(1, "Film", 2020)));
    }

    // ─── taste profile ───

    @Test
    void tasteProfileUsesRealUserActivityAndSkipsSpoilerExcerpts() {
        FanFavorite fav = new FanFavorite();
        Movie favMovie = movie(2, "Magadheera", 2009);
        favMovie.setGenre("Action, Romance");
        fav.setMovie(favMovie);
        when(favoriteRepo.findByUserIdOrderByFavoritedAtDesc(7L)).thenReturn(List.of(fav));

        FanWatchlist watch = new FanWatchlist();
        watch.setMovie(movie(3, "Jersey", 2019));
        when(watchlistRepo.findByUserIdOrderByAddedAtDesc(7L)).thenReturn(List.of(watch));

        MovieReview rated = new MovieReview();
        rated.setMovie(movie(4, "Arjun Reddy", 2017));
        rated.setRating(5);
        rated.setReviewText("Raw and unforgettable");
        MovieReview spoiler = new MovieReview();
        spoiler.setMovie(movie(5, "Karthikeya", 2014));
        spoiler.setRating(4);
        spoiler.setReviewText("The twist is that he dies");
        spoiler.setSpoiler(true);
        when(reviewRepo.findByUserIdOrderByCreatedAtDesc(7L)).thenReturn(List.of(rated, spoiler));

        String taste = service.tasteProfile(7L);
        assertTrue(taste.contains("Magadheera (2009)"), taste);
        assertTrue(taste.contains("Jersey (2019)"), taste);
        assertTrue(taste.contains("Arjun Reddy (2017): 5/5"), taste);
        assertTrue(taste.contains("Raw and unforgettable"), taste);
        assertFalse(taste.contains("twist is that he dies"), taste);
    }

    @Test
    void tasteProfileEmptyForNewUser() {
        assertEquals("", service.tasteProfile(99L));
    }

    // ─── pgvector retrieval + fallback + tier filtering ───

    @Test
    void vectorRetrievalDisplayOnlyUsesDisplayTierQuery() {
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(anyString())).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findSimilarDisplayTier(anyString(), eq("test-embed-model"), isNull(), eq(5)))
                .thenReturn(List.<Object[]>of(candidateRow(10, "Comedy One", 2021, "CC0 context", "CC0")));

        List<CatalogContextService.Candidate> results = service.retrieveSimilar("feel happy", true, 5);

        assertEquals(1, results.size());
        assertEquals("Comedy One", results.get(0).title());
        verify(catalogRepo).findSimilarDisplayTier(anyString(), eq("test-embed-model"), isNull(), eq(5));
        verify(catalogRepo, never()).findSimilarAllVisibleTiers(anyString(), anyString(), anyInt());
    }

    @Test
    void vectorRetrievalFactualUsesBothVisibleTiersQuery() {
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(anyString())).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findSimilarAllVisibleTiers(anyString(), eq("test-embed-model"), eq(5)))
                .thenReturn(List.<Object[]>of(candidateRow(11, "Old Classic", 1965, "CC0 context", "CC0")));

        List<CatalogContextService.Candidate> results = service.retrieveSimilar("Old Classic", false, 5);

        assertEquals(1, results.size());
        verify(catalogRepo).findSimilarAllVisibleTiers(anyString(), eq("test-embed-model"), eq(5));
        verify(catalogRepo, never()).findSimilarDisplayTier(anyString(), anyString(), any(), anyInt());
    }

    @Test
    void fallsBackToKeywordWhenNoEmbeddingsProvider() {
        // Provider disabled (default): no embed call, keyword retrieval serves.
        when(catalogRepo.searchContextByKeyword("happy", "display", 5))
                .thenReturn(List.<Object[]>of(candidateRow(12, "Happy Days", 2007, "", "CC0")));

        List<CatalogContextService.Candidate> results = service.retrieveSimilar("happy", true, 5);

        assertEquals(1, results.size());
        assertEquals("Happy Days", results.get(0).title());
        verify(embeddingProvider, never()).embed(anyString());
    }

    @Test
    void fallsBackToKeywordWhenVectorQueryFails() {
        // e.g. pgvector extension/column absent in this environment.
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(anyString())).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findSimilarDisplayTier(anyString(), anyString(), any(), anyInt()))
                .thenThrow(new RuntimeException("type \"vector\" does not exist"));
        when(catalogRepo.searchContextByKeyword("happy", "display", 5))
                .thenReturn(List.<Object[]>of(candidateRow(12, "Happy Days", 2007, "", "CC0")));

        List<CatalogContextService.Candidate> results = service.retrieveSimilar("happy", true, 5);

        assertEquals(1, results.size());
        assertEquals("Happy Days", results.get(0).title());
    }

    @Test
    void candidateSnippetDroppedWhenLicenseNotAiSafe() {
        when(catalogRepo.searchContextByKeyword("x", "display", 5))
                .thenReturn(List.<Object[]>of(candidateRow(13, "Film", 2020, "TMDB overview", "TMDB")));
        List<CatalogContextService.Candidate> results = service.retrieveCandidates("x", "display", 5);
        assertEquals(1, results.size());
        assertEquals("", results.get(0).contextSnippet());
    }

    // ─── embedding job ───

    @Test
    void embeddingJobSkipsUnchangedContentHash() {
        String context = "CC0 context about a film";
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(catalogRepo.findEmbeddingCandidates(eq("test-embed-model"), eq(0L), anyInt()))
                .thenReturn(List.<Object[]>of(new Object[]{
                        1L, context, "CC0", CatalogContextService.contentHash(context)}));

        var report = service.generateEmbeddingsBatch(10, 0L, false);

        assertEquals(1, report.skippedUnchanged());
        assertEquals(0, report.embedded());
        verify(embeddingProvider, never()).embed(anyString());
        verify(catalogRepo, never()).upsertEmbeddingWithVector(anyLong(), anyString(), anyString(),
                anyInt(), anyString(), anyString());
    }

    @Test
    void embeddingJobSkipsNonAiSafeLicense() {
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(catalogRepo.findEmbeddingCandidates(eq("test-embed-model"), eq(0L), anyInt()))
                .thenReturn(List.<Object[]>of(new Object[]{1L, "TMDB overview", "TMDB", null}));

        var report = service.generateEmbeddingsBatch(10, 0L, false);

        assertEquals(1, report.skippedLicense());
        verify(embeddingProvider, never()).embed(anyString());
    }

    @Test
    void embeddingJobDryRunMakesNoCallsAndNoWrites() {
        // Dry-run works even with the provider disabled: scan + report only.
        when(catalogRepo.findEmbeddingCandidates(eq("test-embed-model"), eq(0L), anyInt()))
                .thenReturn(List.<Object[]>of(
                        new Object[]{1L, "CC0 context one", "CC0", null},
                        new Object[]{2L, "CC0 context two", "CC0",
                                CatalogContextService.contentHash("CC0 context two")}));

        var report = service.generateEmbeddingsBatch(10, 0L, true);

        assertTrue(report.dryRun());
        assertEquals(2, report.scanned());
        assertEquals(1, report.embedded()); // would-embed
        assertEquals(1, report.skippedUnchanged());
        assertEquals(2L, report.lastScannedMovieId());
        verify(embeddingProvider, never()).embed(anyString());
        verify(catalogRepo, never()).upsertEmbeddingWithVector(anyLong(), anyString(), anyString(),
                anyInt(), anyString(), anyString());
    }

    @Test
    void embeddingJobDisabledProviderEmbedsNothing() {
        var report = service.generateEmbeddingsBatch(10, 0L, false);
        assertEquals(0, report.embedded());
        assertTrue(report.note().contains("unavailable"));
        verify(catalogRepo, never()).findEmbeddingCandidates(anyString(), anyLong(), anyInt());
    }

    @Test
    void embeddingJobEmbedsAndRecordsModelVersionDimensionHash() {
        String context = "CC0 context about a film";
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(context)).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findEmbeddingCandidates(eq("test-embed-model"), eq(0L), anyInt()))
                .thenReturn(List.<Object[]>of(new Object[]{9L, context, "CC0", null}));

        var report = service.generateEmbeddingsBatch(10, 0L, false);

        assertEquals(1, report.embedded());
        verify(catalogRepo).upsertEmbeddingWithVector(eq(9L), eq("test-embed-model"),
                eq("test-embed-model-v1"), eq(3), eq("[0.1,0.2,0.3]"),
                eq(CatalogContextService.contentHash(context)));
    }

    @Test
    void embeddingJobFallsBackToTextOnlyWhenVectorColumnAbsent() {
        String context = "CC0 context about a film";
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(context)).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findEmbeddingCandidates(eq("test-embed-model"), eq(0L), anyInt()))
                .thenReturn(List.<Object[]>of(new Object[]{9L, context, "CC0", null}));
        when(catalogRepo.upsertEmbeddingWithVector(anyLong(), anyString(), anyString(),
                anyInt(), anyString(), anyString()))
                .thenThrow(new RuntimeException("column embedding_vector does not exist"));

        var report = service.generateEmbeddingsBatch(10, 0L, false);

        assertEquals(1, report.embedded());
        verify(catalogRepo).upsertEmbeddingTextOnly(eq(9L), anyString(), anyString(),
                anyInt(), anyString(), anyString());
    }

    // ─── Telugu-first mood retrieval (Dec 11, 2026 English-movies bug) ───

    @Test
    void languageCodeDefaultsToTeluguAndHonorsExplicitPreference() {
        assertEquals("te", CatalogContextService.languageCode(null));
        assertEquals("te", CatalogContextService.languageCode(""));
        assertEquals("te", CatalogContextService.languageCode("telugu"));
        assertEquals("te", CatalogContextService.languageCode("te"));
        assertEquals("hi", CatalogContextService.languageCode("Hindi"));
        assertEquals("en", CatalogContextService.languageCode("english"));
        assertEquals("te", CatalogContextService.languageCode("klingon"));
    }

    @Test
    void moodRetrievalDefaultsToTeluguFilter() {
        when(catalogRepo.findDisplayCandidatesByGenre("comedy", "te", 15))
                .thenReturn(List.<Object[]>of(
                        candidateRow(1, "Telugu Comedy 1", 2020, "", "CC0"),
                        candidateRow(2, "Telugu Comedy 2", 2021, "", "CC0"),
                        candidateRow(3, "Telugu Comedy 3", 2022, "", "CC0"),
                        candidateRow(4, "Telugu Comedy 4", 2023, "", "CC0"),
                        candidateRow(5, "Telugu Comedy 5", 2024, "", "CC0")));
        when(catalogRepo.findTopDisplayCandidates("te", 15)).thenReturn(List.of());

        List<CatalogContextService.Candidate> results =
                service.retrieveCandidatesForMood("feel happy", List.of("comedy"), 15, null);

        assertEquals(5, results.size());
        verify(catalogRepo).findDisplayCandidatesByGenre("comedy", "te", 15);
        // Pool met the minimum: filter must NOT relax to unfiltered.
        verify(catalogRepo, never()).findDisplayCandidatesByGenre(eq("comedy"), isNull(), anyInt());
        verify(catalogRepo, never()).findTopDisplayCandidates(isNull(), anyInt());
    }

    @Test
    void moodRetrievalHonorsExplicitLanguagePreference() {
        when(catalogRepo.findDisplayCandidatesByGenre("comedy", "hi", 15))
                .thenReturn(List.<Object[]>of(
                        candidateRow(1, "Hindi Comedy 1", 2020, "", "CC0"),
                        candidateRow(2, "Hindi Comedy 2", 2021, "", "CC0"),
                        candidateRow(3, "Hindi Comedy 3", 2022, "", "CC0"),
                        candidateRow(4, "Hindi Comedy 4", 2023, "", "CC0"),
                        candidateRow(5, "Hindi Comedy 5", 2024, "", "CC0")));
        when(catalogRepo.findTopDisplayCandidates("hi", 15)).thenReturn(List.of());

        List<CatalogContextService.Candidate> results =
                service.retrieveCandidatesForMood("feel happy", List.of("comedy"), 15, "hindi");

        assertEquals(5, results.size());
        verify(catalogRepo).findDisplayCandidatesByGenre("comedy", "hi", 15);
        verify(catalogRepo, never()).findDisplayCandidatesByGenre(eq("comedy"), eq("te"), anyInt());
    }

    @Test
    void moodRetrievalRelaxesFilterWhenLanguagePoolTooSmall() {
        // Only 2 Telugu candidates: unfiltered candidates merge in AFTER them.
        when(catalogRepo.findDisplayCandidatesByGenre("comedy", "te", 15))
                .thenReturn(List.<Object[]>of(
                        candidateRow(1, "Telugu Comedy 1", 2020, "", "CC0"),
                        candidateRow(2, "Telugu Comedy 2", 2021, "", "CC0")));
        when(catalogRepo.findTopDisplayCandidates("te", 15)).thenReturn(List.of());
        when(catalogRepo.findDisplayCandidatesByGenre(eq("comedy"), isNull(), eq(15)))
                .thenReturn(List.<Object[]>of(
                        candidateRow(3, "Other Comedy 1", 2019, "", "CC0"),
                        candidateRow(4, "Other Comedy 2", 2018, "", "CC0"),
                        candidateRow(5, "Other Comedy 3", 2017, "", "CC0"),
                        candidateRow(6, "Other Comedy 4", 2016, "", "CC0")));
        when(catalogRepo.findTopDisplayCandidates(isNull(), eq(15))).thenReturn(List.of());

        List<CatalogContextService.Candidate> results =
                service.retrieveCandidatesForMood("feel happy", List.of("comedy"), 15, null);

        assertEquals(6, results.size());
        assertEquals("Telugu Comedy 1", results.get(0).title());
        assertEquals("Telugu Comedy 2", results.get(1).title());
        verify(catalogRepo).findDisplayCandidatesByGenre(eq("comedy"), isNull(), eq(15));
    }

    @Test
    void moodVectorRetrievalIsLanguageFiltered() {
        when(embeddingProvider.isAvailable()).thenReturn(true);
        when(embeddingProvider.embed(anyString())).thenReturn(Optional.of(new float[]{0.1f, 0.2f, 0.3f}));
        when(catalogRepo.findSimilarDisplayTier(anyString(), eq("test-embed-model"), eq("te"), eq(15)))
                .thenReturn(List.<Object[]>of(
                        candidateRow(1, "Telugu One", 2020, "CC0 context", "CC0"),
                        candidateRow(2, "Telugu Two", 2021, "CC0 context", "CC0"),
                        candidateRow(3, "Telugu Three", 2022, "CC0 context", "CC0"),
                        candidateRow(4, "Telugu Four", 2023, "CC0 context", "CC0"),
                        candidateRow(5, "Telugu Five", 2024, "CC0 context", "CC0")));
        when(catalogRepo.findDisplayCandidatesByGenre(anyString(), eq("te"), anyInt()))
                .thenReturn(List.of());
        when(catalogRepo.findTopDisplayCandidates(eq("te"), anyInt())).thenReturn(List.of());

        List<CatalogContextService.Candidate> results =
                service.retrieveCandidatesForMood("feel happy", List.of("comedy"), 15, null);

        assertEquals(5, results.size());
        verify(catalogRepo).findSimilarDisplayTier(anyString(), eq("test-embed-model"), eq("te"), eq(15));
    }
}
