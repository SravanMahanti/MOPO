package com.mopo.buzz;

import com.mopo.service.GeminiService;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/**
 * Studio buzz REST API at /api/v1/buzz/**. SecurityConfig (owned by the
 * parallel catalog build, not edited here) does not permitAll this path,
 * so every endpoint requires authentication by default — correct for a
 * studio-facing tool. Honest empty/disabled states everywhere; no mock
 * numbers (the old MovieTalkService random sentiment is not used here).
 */
@RestController
@RequestMapping("/api/v1/buzz")
public class BuzzApiController {

    private final BuzzTrackedMovieRepository trackedRepo;
    private final BuzzQueryRepository queryRepo;
    private final BuzzAlertRepository alertRepo;
    private final BuzzBriefRepository briefRepo;
    private final BuzzCuratedEmbedRepository embedRepo;
    private final BuzzIngestService ingestService;
    private final BuzzMetricsService metricsService;
    private final BuzzAlertService alertService;
    private final DailyBriefService briefService;
    private final CuratedEmbedService embedService;
    private final GdeltNewsClient gdeltClient;
    private final YouTubeBuzzClient youtubeClient;
    private final BuzzQuotaGuard quotaGuard;
    private final BuzzClassifier classifier;
    private final GeminiService geminiService;
    private final QueryPackBuilder queryPackBuilder;

    public BuzzApiController(BuzzTrackedMovieRepository trackedRepo, BuzzQueryRepository queryRepo,
                             BuzzAlertRepository alertRepo, BuzzBriefRepository briefRepo,
                             BuzzCuratedEmbedRepository embedRepo, BuzzIngestService ingestService,
                             BuzzMetricsService metricsService, BuzzAlertService alertService,
                             DailyBriefService briefService, CuratedEmbedService embedService,
                             GdeltNewsClient gdeltClient, YouTubeBuzzClient youtubeClient,
                             BuzzQuotaGuard quotaGuard, BuzzClassifier classifier,
                             GeminiService geminiService, QueryPackBuilder queryPackBuilder) {
        this.trackedRepo = trackedRepo;
        this.queryRepo = queryRepo;
        this.alertRepo = alertRepo;
        this.briefRepo = briefRepo;
        this.embedRepo = embedRepo;
        this.ingestService = ingestService;
        this.metricsService = metricsService;
        this.alertService = alertService;
        this.briefService = briefService;
        this.embedService = embedService;
        this.gdeltClient = gdeltClient;
        this.youtubeClient = youtubeClient;
        this.quotaGuard = quotaGuard;
        this.classifier = classifier;
        this.geminiService = geminiService;
        this.queryPackBuilder = queryPackBuilder;
    }

    // ---- DTOs -------------------------------------------------------------

    public record TrackedMovieRequest(Long movieId, String titleEn, String titleTe, String heroName,
                                      String heroineName, String directorName, String hashtagsCsv,
                                      String misspellingsCsv, LocalDate releaseDate, String trackingPhase) {
    }

    public record TrackedMovieDto(Long id, Long movieId, String titleEn, String titleTe, String heroName,
                                  String directorName, LocalDate releaseDate, boolean active,
                                  String trackingPhase, List<String> queryPackPreview) {
    }

    public record EmbedRequest(String url) {
    }

    public record EmbedDto(Long id, String postUrl, String statusId, String authorName, String authorUrl,
                           String embedHtml, String label, String status) {
    }

    // ---- Status -----------------------------------------------------------

    @GetMapping("/status")
    public Map<String, Object> status() {
        return Map.of(
                "youtubeEnabled", youtubeClient.isEnabled(),
                "youtubeQuota", quotaGuard.snapshot(),
                "geminiConfigured", geminiService != null && geminiService.isConfigured(),
                "classifierRequestsUsedToday", classifier.requestsUsedToday(),
                "classifierMaxRequestsPerDay", classifier.maxRequestsPerDay(),
                "sentimentLabel", "visible-comment sentiment");
    }

    // ---- Tracked movies CRUD-lite -----------------------------------------

    @GetMapping("/tracked")
    public List<TrackedMovieDto> listTracked() {
        return trackedRepo.findAllByOrderByCreatedAtDesc().stream().map(this::toDto).toList();
    }

    @PostMapping("/tracked")
    public ResponseEntity<?> createTracked(@RequestBody TrackedMovieRequest req) {
        if (req.titleEn() == null || req.titleEn().isBlank()) {
            return badRequest("titleEn is required");
        }
        BuzzTrackedMovie movie = new BuzzTrackedMovie();
        applyRequest(movie, req);
        movie.setActive(true);
        return ResponseEntity.status(HttpStatus.CREATED).body(toDto(trackedRepo.save(movie)));
    }

    @GetMapping("/tracked/{id}")
    public ResponseEntity<?> getTracked(@PathVariable Long id) {
        return trackedRepo.findById(id)
                .<ResponseEntity<?>>map(m -> ResponseEntity.ok(toDto(m)))
                .orElseGet(() -> notFound("tracked movie"));
    }

    @PutMapping("/tracked/{id}")
    public ResponseEntity<?> updateTracked(@PathVariable Long id, @RequestBody TrackedMovieRequest req) {
        return trackedRepo.findById(id).<ResponseEntity<?>>map(m -> {
            applyRequest(m, req);
            return ResponseEntity.ok(toDto(trackedRepo.save(m)));
        }).orElseGet(() -> notFound("tracked movie"));
    }

    /** Soft delete: stop tracking, keep history/aggregates. */
    @DeleteMapping("/tracked/{id}")
    public ResponseEntity<?> deactivateTracked(@PathVariable Long id) {
        return trackedRepo.findById(id).<ResponseEntity<?>>map(m -> {
            m.setActive(false);
            trackedRepo.save(m);
            return ResponseEntity.ok(Map.of("id", id, "active", false));
        }).orElseGet(() -> notFound("tracked movie"));
    }

    @GetMapping("/tracked/{id}/queries")
    public ResponseEntity<?> queries(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(queryRepo.findByTrackedMovieIdOrderByIdAsc(id).stream()
                .map(q -> Map.of("id", q.getId(), "queryText", q.getQueryText(),
                        "queryKind", q.getQueryKind(), "active", Boolean.TRUE.equals(q.getActive())))
                .toList());
    }

    // ---- Ingest / dashboard / brief / alerts ------------------------------

    @PostMapping("/tracked/{id}/ingest")
    public ResponseEntity<?> ingest(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(ingestService.ingest(id));
    }

    @GetMapping("/tracked/{id}/dashboard")
    public ResponseEntity<?> dashboard(@PathVariable Long id,
                                       @RequestParam(defaultValue = "7") int days) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(metricsService.summary(id, days));
    }

    @GetMapping("/tracked/{id}/brief")
    public ResponseEntity<?> brief(@PathVariable Long id,
                                   @RequestParam(required = false)
                                   @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate date) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        LocalDate d = date == null ? LocalDate.now() : date;
        return briefRepo.findTopByTrackedMovieIdAndBriefDateOrderByCreatedAtDesc(id, d)
                .<ResponseEntity<?>>map(b -> ResponseEntity.ok(briefDto(b)))
                .orElseGet(() -> ResponseEntity.ok(Map.of(
                        "status", "EMPTY",
                        "detail", "No brief generated for " + d + " yet. POST /tracked/" + id + "/brief/generate")));
    }

    @PostMapping("/tracked/{id}/brief/generate")
    public ResponseEntity<?> generateBrief(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(briefDto(briefService.generate(id, LocalDate.now())));
    }

    @GetMapping("/tracked/{id}/alerts")
    public ResponseEntity<?> alerts(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(alertRepo.findByTrackedMovieIdOrderByCreatedAtDesc(id).stream()
                .map(a -> Map.of("id", a.getId(), "alertType", a.getAlertType(),
                        "severity", a.getSeverity(), "title", a.getTitle(),
                        "detail", a.getDetail() == null ? "" : a.getDetail(),
                        "acknowledged", Boolean.TRUE.equals(a.getAcknowledged()),
                        "createdAt", String.valueOf(a.getCreatedAt())))
                .toList());
    }

    @PostMapping("/tracked/{id}/alerts/evaluate")
    public ResponseEntity<?> evaluateAlerts(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(Map.of("alertsCreated", alertService.evaluate(id).size()));
    }

    // ---- Curated X embeds ---------------------------------------------------

    @GetMapping("/tracked/{id}/embeds")
    public ResponseEntity<?> embeds(@PathVariable Long id) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        return ResponseEntity.ok(embedRepo.findByTrackedMovieIdAndStatusOrderByCreatedAtDesc(id, "ACTIVE")
                .stream().map(this::toEmbedDto).toList());
    }

    @PostMapping("/tracked/{id}/embeds")
    public ResponseEntity<?> addEmbed(@PathVariable Long id, @RequestBody EmbedRequest req) {
        if (trackedRepo.findById(id).isEmpty()) return notFound("tracked movie");
        try {
            return ResponseEntity.status(HttpStatus.CREATED)
                    .body(toEmbedDto(embedService.add(id, req.url(), null)));
        } catch (IllegalArgumentException e) {
            return badRequest(e.getMessage());
        }
    }

    @DeleteMapping("/embeds/{embedId}")
    public ResponseEntity<?> deleteEmbed(@PathVariable Long embedId) {
        return embedRepo.findById(embedId).<ResponseEntity<?>>map(e -> {
            embedRepo.delete(e);
            return ResponseEntity.ok(Map.of("id", embedId, "deleted", true));
        }).orElseGet(() -> notFound("embed"));
    }

    @PostMapping("/embeds/{embedId}/revalidate")
    public ResponseEntity<?> revalidateEmbed(@PathVariable Long embedId) {
        return embedRepo.findById(embedId).<ResponseEntity<?>>map(
                        e -> ResponseEntity.ok(toEmbedDto(embedService.revalidate(e))))
                .orElseGet(() -> notFound("embed"));
    }

    // ---- News strip ---------------------------------------------------------

    @GetMapping("/tracked/{id}/news")
    public ResponseEntity<?> news(@PathVariable Long id) {
        var movie = trackedRepo.findById(id);
        if (movie.isEmpty()) return notFound("tracked movie");
        String query = "\"" + movie.get().getTitleEn() + "\" movie";
        return ResponseEntity.ok(gdeltClient.fetchNews(query, 20));
    }

    // ---- Helpers ------------------------------------------------------------

    private void applyRequest(BuzzTrackedMovie m, TrackedMovieRequest req) {
        if (req.movieId() != null) m.setMovieId(req.movieId());
        if (req.titleEn() != null && !req.titleEn().isBlank()) m.setTitleEn(req.titleEn().trim());
        m.setTitleTe(req.titleTe());
        m.setHeroName(req.heroName());
        m.setHeroineName(req.heroineName());
        m.setDirectorName(req.directorName());
        m.setHashtagsCsv(req.hashtagsCsv());
        m.setMisspellingsCsv(req.misspellingsCsv());
        m.setReleaseDate(req.releaseDate());
        m.setTrackingPhase(req.trackingPhase() == null ? "PRE_RELEASE" : req.trackingPhase());
        if (m.getActive() == null) m.setActive(true);
    }

    private TrackedMovieDto toDto(BuzzTrackedMovie m) {
        return new TrackedMovieDto(m.getId(), m.getMovieId(), m.getTitleEn(), m.getTitleTe(),
                m.getHeroName(), m.getDirectorName(), m.getReleaseDate(),
                Boolean.TRUE.equals(m.getActive()), m.getTrackingPhase(),
                queryPackBuilder.build(m).stream().map(QueryPackBuilder.QuerySpec::queryText).toList());
    }

    private EmbedDto toEmbedDto(BuzzCuratedEmbed e) {
        return new EmbedDto(e.getId(), e.getPostUrl(), e.getStatusId(), e.getAuthorName(),
                e.getAuthorUrl(), e.getEmbedHtml(), e.getLabel(), e.getStatus());
    }

    private Map<String, Object> briefDto(BuzzBrief b) {
        return Map.of("id", b.getId(), "trackedMovieId", b.getTrackedMovieId(),
                "briefDate", b.getBriefDate().toString(),
                "headline", b.getHeadline() == null ? "" : b.getHeadline(),
                "body", b.getBody() == null ? "" : b.getBody(),
                "sampleN", b.getSampleN(), "generatedBy", b.getGeneratedBy());
    }

    private ResponseEntity<?> badRequest(String msg) {
        return ResponseEntity.badRequest().body(Map.of("error", msg));
    }

    private ResponseEntity<?> notFound(String what) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND).body(Map.of("error", what + " not found"));
    }
}
