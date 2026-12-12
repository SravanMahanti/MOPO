package com.mopo.service;

import com.mopo.dto.WikidataFilm;
import com.mopo.service.WikidataCatalogImportService.ImportResult;
import com.mopo.service.WikidataImportJobService.JobView;
import com.mopo.service.WikidataImportJobService.Status;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Async write-job behavior: start returns immediately, chunks are
 * aggregated, a second start while RUNNING is rejected, failures
 * surface in the job view. The import service itself is mocked —
 * its matching/write logic is covered by
 * {@link WikidataCatalogImportServiceTest}.
 */
@ExtendWith(MockitoExtension.class)
class WikidataImportJobServiceTest {

    @Mock
    private WikidataCatalogImportService importService;

    private static List<WikidataFilm> films(int n) {
        return IntStream.range(0, n)
                .mapToObj(i -> new WikidataFilm(
                        "Q" + i, "Film " + i, null, List.of(), null, 2000,
                        List.of(), List.of(), List.of(), null, null))
                .toList();
    }

    private static ImportResult result(int total, int createdContext) {
        return new ImportResult(false, total, 0, 0, 0, 0, 0,
                createdContext, 0, 0, 0);
    }

    private JobView awaitFinished(WikidataImportJobService jobs, String jobId)
            throws InterruptedException {
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(10);
        while (System.nanoTime() < deadline) {
            JobView view = jobs.get(jobId).orElseThrow();
            if (view.status() != Status.RUNNING) {
                return view;
            }
            Thread.sleep(10);
        }
        fail("job did not finish in 10s");
        return null;
    }

    @Test
    void startRunsBulkAndReportsProgress() throws Exception {
        // Bulk path reports progress per batch; simulate two callbacks.
        when(importService.importFilmsBulk(anyList(), any()))
                .thenAnswer(inv -> {
                    List<?> all = inv.getArgument(0);
                    WikidataCatalogImportService.ProgressListener progress =
                            inv.getArgument(1);
                    progress.onProgress(60, result(60, 60));
                    progress.onProgress(all.size(), result(all.size(), all.size()));
                    return result(all.size(), all.size());
                });
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor());

        Optional<JobView> started = jobs.start(films(120));
        assertTrue(started.isPresent());
        assertEquals(120, started.get().totalFilms());

        JobView done = awaitFinished(jobs, started.get().jobId());
        assertEquals(Status.COMPLETED, done.status());
        assertEquals(120, done.processedFilms());
        assertNotNull(done.report());
        assertEquals(120, done.report().totalFilms());
        assertEquals(120, done.report().createdContextOnly());
        assertNull(done.error());
        verify(importService, times(1)).importFilmsBulk(anyList(), any());
    }

    @Test
    void secondStartWhileRunningIsRejected() throws Exception {
        CountDownLatch release = new CountDownLatch(1);
        when(importService.importFilmsBulk(anyList(), any()))
                .thenAnswer(inv -> {
                    release.await(10, TimeUnit.SECONDS);
                    return result(1, 1);
                });
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor());

        Optional<JobView> first = jobs.start(films(1));
        assertTrue(first.isPresent());
        assertTrue(jobs.start(films(1)).isEmpty(),
                "concurrent write job must be rejected");

        release.countDown();
        assertEquals(Status.COMPLETED,
                awaitFinished(jobs, first.get().jobId()).status());
        // After completion a new job may start.
        assertTrue(jobs.start(films(1)).isPresent());
    }

    @Test
    void failureSurfacesInJobView() throws Exception {
        when(importService.importFilmsBulk(anyList(), any()))
                .thenThrow(new IllegalStateException("db down"));
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor());

        JobView done = awaitFinished(jobs,
                jobs.start(films(10)).orElseThrow().jobId());
        assertEquals(Status.FAILED, done.status());
        assertTrue(done.error().contains("db down"));
        assertEquals(0, done.processedFilms());
    }

    @Test
    void startFromUrlReturnsBeforeFetchCompletes() throws Exception {
        // The whole point of the URL start: the request thread must
        // not wait for fetch/parse/import. Block the fetcher and
        // assert start() still returns with a RUNNING job.
        CountDownLatch release = new CountDownLatch(1);
        when(importService.importFilmsBulk(anyList(), any()))
                .thenAnswer(inv -> result(((List<?>) inv.getArgument(0)).size(), 1));
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor(),
                url -> {
                    release.await(10, TimeUnit.SECONDS);
                    return films(75);
                });

        long t0 = System.nanoTime();
        Optional<JobView> started = jobs.startFromUrl(
                "https://raw.githubusercontent.com/SravanMahanti/MOPO/main/payload.json");
        long elapsedMs = (System.nanoTime() - t0) / 1_000_000;
        assertTrue(started.isPresent());
        assertEquals(Status.RUNNING, started.get().status());
        assertTrue(elapsedMs < 2000,
                "start must return fast, took " + elapsedMs + "ms");

        release.countDown();
        JobView done = awaitFinished(jobs, started.get().jobId());
        assertEquals(Status.COMPLETED, done.status());
        assertEquals(75, done.totalFilms());
        assertEquals(75, done.processedFilms());
    }

    @Test
    void startFromUrlRejectsNonAllowlistedHost() {
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor(), url -> films(1));
        assertThrows(IllegalArgumentException.class,
                () -> jobs.startFromUrl("https://evil.example.com/payload.json"));
        assertThrows(IllegalArgumentException.class,
                () -> jobs.startFromUrl(
                        "http://raw.githubusercontent.com/x/y.json"));
        assertThrows(IllegalArgumentException.class,
                () -> jobs.startFromUrl(null));
    }

    @Test
    void fetchFailureSurfacesInJobView() throws Exception {
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor(),
                url -> {
                    throw new IllegalStateException("HTTP 404");
                });
        JobView done = awaitFinished(jobs, jobs.startFromUrl(
                "https://raw.githubusercontent.com/SravanMahanti/MOPO/main/payload.json")
                .orElseThrow().jobId());
        assertEquals(Status.FAILED, done.status());
        assertTrue(done.error().contains("Payload fetch failed"));
        verifyNoInteractions(importService);
    }

    @Test
    void unknownJobIsEmpty() {
        var jobs = new WikidataImportJobService(importService,
                Executors.newSingleThreadExecutor());
        assertTrue(jobs.get("no-such-job").isEmpty());
    }
}
