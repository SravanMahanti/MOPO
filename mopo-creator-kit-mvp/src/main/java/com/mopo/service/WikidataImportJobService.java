package com.mopo.service;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.dto.WikidataFilm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.Supplier;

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
        // Mutable: for URL-started jobs the count is unknown until
        // the background thread has fetched and parsed the payload.
        volatile int totalFilms;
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

    /** Fetches and parses the film payload for a URL-started job.
     *  Runs on the job thread, never on the request thread. */
    @FunctionalInterface
    interface PayloadFetcher {
        List<WikidataFilm> fetch(String payloadUrl) throws Exception;
    }

    private final WikidataCatalogImportService importService;
    private final ExecutorService executor;
    private final PayloadFetcher payloadFetcher;
    private final Map<String, Job> jobs = new ConcurrentHashMap<>();
    private final AtomicReference<Job> running = new AtomicReference<>();

    // @Autowired is required: with multiple constructors and no
    // default constructor, Spring cannot pick one and the context
    // fails to start (Render deploys of f3a1c70b/7913776d failed
    // Dec 12, 2026; old code kept serving, /jobs 404'd).
    @Autowired
    public WikidataImportJobService(WikidataCatalogImportService importService,
                                    ObjectMapper objectMapper) {
        this(importService, Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "wikidata-import-job");
            t.setDaemon(true);
            return t;
        }), url -> fetchPayload(url, objectMapper));
    }

    WikidataImportJobService(WikidataCatalogImportService importService,
                             ExecutorService executor) {
        this(importService, executor, url -> {
            throw new IllegalStateException("no payload fetcher configured");
        });
    }

    WikidataImportJobService(WikidataCatalogImportService importService,
                             ExecutorService executor,
                             PayloadFetcher payloadFetcher) {
        this.importService = importService;
        this.executor = executor;
        this.payloadFetcher = payloadFetcher;
    }

    /**
     * Only the committed payload host may be fetched server-side.
     * Anything else is rejected before a job is created (SSRF guard:
     * the URL is caller-supplied).
     */
    static URI validatePayloadUrl(String payloadUrl) {
        URI uri;
        try {
            uri = URI.create(payloadUrl == null ? "" : payloadUrl.trim());
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException("Invalid payloadUrl");
        }
        if (!"https".equalsIgnoreCase(uri.getScheme())
                || !"raw.githubusercontent.com".equalsIgnoreCase(uri.getHost())) {
            throw new IllegalArgumentException(
                    "payloadUrl must be an https://raw.githubusercontent.com URL");
        }
        return uri;
    }

    private static List<WikidataFilm> fetchPayload(String payloadUrl,
                                                   ObjectMapper objectMapper)
            throws Exception {
        URI uri = validatePayloadUrl(payloadUrl);
        HttpClient client = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(30))
                .build();
        HttpResponse<String> response = client.send(
                HttpRequest.newBuilder(uri)
                        .timeout(Duration.ofMinutes(2))
                        .header("Accept", "application/json")
                        .GET()
                        .build(),
                HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() != 200) {
            throw new IllegalStateException(
                    "Payload fetch failed: HTTP " + response.statusCode());
        }
        return objectMapper.readValue(response.body(),
                new TypeReference<List<WikidataFilm>>() { });
    }

    /**
     * Start a write job. Empty if a job is already RUNNING (caller
     * maps that to HTTP 409).
     */
    public synchronized Optional<JobView> start(List<WikidataFilm> films) {
        // Copy: the request body list must not be mutated by the caller
        // while the job reads it.
        List<WikidataFilm> payload = List.copyOf(films);
        return startJob(payload.size(), () -> payload);
    }

    /**
     * Start a write job from a payload URL. The request that calls
     * this carries only the URL (a few hundred bytes): live Dec 12,
     * 2026, POSTing the full 2.25MB / 7,311-film body through the
     * Vercel rewrite proxy never returned the 202 (502 after ~2 min,
     * no job created), even though this start path itself does no
     * heavy work — the body transfer/deserialization before the
     * controller was the bottleneck. Fetch + parse now happen on
     * the job thread. Throws IllegalArgumentException for a
     * non-allowlisted URL; empty if a job is already RUNNING.
     */
    public synchronized Optional<JobView> startFromUrl(String payloadUrl) {
        validatePayloadUrl(payloadUrl);
        return startJob(0, () -> {
            try {
                return payloadFetcher.fetch(payloadUrl);
            } catch (Exception e) {
                throw new IllegalStateException(
                        "Payload fetch failed: " + e.getMessage(), e);
            }
        });
    }

    private synchronized Optional<JobView> startJob(
            int expectedFilms, Supplier<List<WikidataFilm>> payloadSupplier) {
        Job current = running.get();
        if (current != null && current.status == Status.RUNNING) {
            return Optional.empty();
        }
        Job job = new Job(expectedFilms);
        jobs.put(job.id, job);
        running.set(job);
        executor.submit(() -> run(job, payloadSupplier));
        logger.info("Wikidata import job {} started ({} films expected)",
                job.id, expectedFilms);
        return Optional.of(job.view());
    }

    public Optional<JobView> get(String jobId) {
        Job job = jobs.get(jobId);
        return job == null ? Optional.empty() : Optional.of(job.view());
    }

    private void run(Job job, Supplier<List<WikidataFilm>> payloadSupplier) {
        try {
            List<WikidataFilm> films = payloadSupplier.get();
            job.totalFilms = films.size();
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
