package com.mopo.service;

import com.mopo.dto.WikidataFilm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Runs the Wikidata import write as a background job.
 *
 * <p>Why: the write path does many per-film saves against a DB in
 * Singapore from a backend in Oregon. Live Dec 12, 2026, every
 * synchronous write size blew the Vercel proxy timeout (~60s, HTTP
 * 502, nothing committed): 7,311 films in one request, 500-film
 * chunks, and even a 50-film chunk. Dry-run (read-only matching,
 * 500/chunk ~8s) stays synchronous; the write now starts a job and
 * returns immediately, and the admin page polls for status.
 *
 * <p>The job processes the payload in {@link #CHUNK_SIZE}-film chunks,
 * each chunk one {@code importFilms} transaction, so progress is real
 * and a failure mid-job leaves earlier chunks committed. Matching is
 * idempotent, so re-running after a failure is safe.
 *
 * <p>Job state is in-memory only (single backend instance). A restart
 * loses job status — the import itself remains rerunnable. Only one
 * write job runs at a time; a second start while one is RUNNING is
 * rejected so two jobs never write concurrently.
 */
@Service
public class WikidataImportJobService {

    private static final Logger logger =
            LoggerFactory.getLogger(WikidataImportJobService.class);

    /** Films per transactional chunk inside the job. Small enough that
     *  each chunk commits in reasonable time across the cross-region
     *  DB link; chunking here is about transaction size/progress, not
     *  proxy timeouts (the job runs server-side). */
    static final int CHUNK_SIZE = 50;

    public enum Status { RUNNING, COMPLETED, FAILED }

    /** Immutable snapshot returned to the admin page. */
    public record JobView(
            String jobId,
            Status status,
            int totalFilms,
            int processedFilms,
            Instant startedAt,
            Instant finishedAt,
            WikidataCatalogImportService.ImportResult report,
            String error) {
    }

    private static final class Job {
        final String id = UUID.randomUUID().toString();
        final int totalFilms;
        final Instant startedAt = Instant.now();
        volatile Status status = Status.RUNNING;
        volatile int processedFilms;
        volatile Instant finishedAt;
        volatile WikidataCatalogImportService.ImportResult report;
        volatile String error;

        Job(int totalFilms) {
            this.totalFilms = totalFilms;
        }

        JobView view() {
            return new JobView(id, status, totalFilms, processedFilms,
                    startedAt, finishedAt, report, error);
        }
    }

    private final WikidataCatalogImportService importService;
    private final ExecutorService executor;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final AtomicReference<Job> running = new AtomicReference<>();

    public WikidataImportJobService(WikidataCatalogImportService importService) {
        this(importService, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "wikidata-import-job");
            t.setDaemon(true);
            return t;
        }));
    }

    WikidataImportJobService(WikidataCatalogImportService importService,
                             ExecutorService executor) {
        this.importService = importService;
        this.executor = executor;
    }

    /**
     * Start a write job. Empty if a job is already RUNNING (caller
     * maps that to HTTP 409).
     */
    public synchronized Optional<JobView> start(List<WikidataFilm> films) {
        Job current = running.get();
        if (current != null && current.status == Status.RUNNING) {
            return Optional.empty();
        }
        Job job = new Job(films.size());
        jobs.put(job.id, job);
        running.set(job);
        // Copy: the request body list must not be mutated by the caller
        // while the job reads it.
        List<WikidataFilm> payload = List.copyOf(films);
        executor.submit(() -> run(job, payload));
        logger.info("Wikidata import job {} started ({} films)",
                job.id, payload.size());
        return Optional.of(job.view());
    }

    public Optional<JobView> get(String jobId) {
        Job job = jobs.get(jobId);
        return job == null ? Optional.empty() : Optional.of(job.view());
    }

    private void run(Job job, List<WikidataFilm> films) {
        try {
            WikidataCatalogImportService.ImportResult total = null;
            for (int i = 0; i < films.size(); i += CHUNK_SIZE) {
                List<WikidataFilm> chunk = films.subList(
                        i, Math.min(films.size(), i + CHUNK_SIZE));
                WikidataCatalogImportService.ImportResult part =
                        importService.importFilms(chunk, false);
                total = total == null ? part : add(total, part);
                job.processedFilms = Math.min(films.size(), i + CHUNK_SIZE);
                job.report = total;
            }
            if (total == null) {
                total = new WikidataCatalogImportService.ImportResult(
                        false, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
                job.report = total;
            }
            job.status = Status.COMPLETED;
            logger.info("Wikidata import job {} completed: {}",
                    job.id, total);
        } catch (Exception e) {
            job.status = Status.FAILED;
            job.error = e.getClass().getSimpleName() + ": " + e.getMessage();
            logger.error("Wikidata import job {} failed after {}/{} films",
                    job.id, job.processedFilms, job.totalFilms, e);
        } finally {
            job.finishedAt = Instant.now();
            running.compareAndSet(job, null);
        }
    }

    private static WikidataCatalogImportService.ImportResult add(
            WikidataCatalogImportService.ImportResult a,
            WikidataCatalogImportService.ImportResult b) {
        return new WikidataCatalogImportService.ImportResult(
                false,
                a.totalFilms() + b.totalFilms(),
                a.matchedByTmdbId() + b.matchedByTmdbId(),
                a.matchedByQid() + b.matchedByQid(),
                a.matchedByImdbId() + b.matchedByImdbId(),
                a.matchedFuzzyStrong() + b.matchedFuzzyStrong(),
                a.matchedFuzzyMedium() + b.matchedFuzzyMedium(),
                a.createdContextOnly() + b.createdContextOnly(),
                a.createdHidden() + b.createdHidden(),
                a.updatedExisting() + b.updatedExisting(),
                a.skippedNoTitle() + b.skippedNoTitle());
    }
}
