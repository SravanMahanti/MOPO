package com.mopo.buzz;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * One ingest run for a tracked movie (research pipeline):
 * query pack → search.list → relevance gate → stats snapshots (append-only)
 * → stratified comment sampling with exact dedupe → batch classification
 * → daily aggregate → threshold alerts.
 *
 * <p>Bounded by design: max queries/run (search bucket is 100/day for the
 * whole app), capped videos/comments, classifier request cap. With no
 * YouTube API key it returns a disabled result and writes nothing — no
 * mock data, ever. Every ingested row carries source lineage
 * (api_method, fetched_at, quota_cost, retention_class); comment text gets
 * a 30-day retention expiry.</p>
 */
@Service
public class BuzzIngestService {

    private static final Logger log = LoggerFactory.getLogger(BuzzIngestService.class);
    static final int COMMENT_RETENTION_DAYS = 30;

    private final BuzzTrackedMovieRepository trackedRepo;
    private final BuzzQueryRepository queryRepo;
    private final BuzzSourceChannelRepository channelRepo;
    private final BuzzSourceVideoRepository videoRepo;
    private final BuzzVideoSnapshotRepository snapshotRepo;
    private final BuzzCommentSampleRepository sampleRepo;
    private final BuzzCommentClassificationRepository classificationRepo;
    private final YouTubeBuzzClient youtube;
    private final QueryPackBuilder queryPackBuilder;
    private final RelevanceGate relevanceGate;
    private final CommentSampler sampler;
    private final BuzzClassifier classifier;
    private final BuzzMetricsService metricsService;
    private final BuzzAlertService alertService;

    private final int maxQueriesPerRun;
    private final int videosPerQuery;
    private final int commentVideosPerRun;
    private final int commentsPerVideo;
    private final int sampleCapPerRun;

    @Autowired
    public BuzzIngestService(BuzzTrackedMovieRepository trackedRepo, BuzzQueryRepository queryRepo,
                             BuzzSourceChannelRepository channelRepo, BuzzSourceVideoRepository videoRepo,
                             BuzzVideoSnapshotRepository snapshotRepo, BuzzCommentSampleRepository sampleRepo,
                             BuzzCommentClassificationRepository classificationRepo,
                             YouTubeBuzzClient youtube, QueryPackBuilder queryPackBuilder,
                             RelevanceGate relevanceGate, CommentSampler sampler,
                             BuzzClassifier classifier, BuzzMetricsService metricsService,
                             BuzzAlertService alertService,
                             @Value("${mopo.buzz.ingest.max-queries-per-run:6}") int maxQueriesPerRun,
                             @Value("${mopo.buzz.ingest.videos-per-query:10}") int videosPerQuery,
                             @Value("${mopo.buzz.ingest.comment-videos-per-run:10}") int commentVideosPerRun,
                             @Value("${mopo.buzz.ingest.comments-per-video:100}") int commentsPerVideo,
                             @Value("${mopo.buzz.ingest.sample-cap-per-run:800}") int sampleCapPerRun) {
        this.trackedRepo = trackedRepo;
        this.queryRepo = queryRepo;
        this.channelRepo = channelRepo;
        this.videoRepo = videoRepo;
        this.snapshotRepo = snapshotRepo;
        this.sampleRepo = sampleRepo;
        this.classificationRepo = classificationRepo;
        this.youtube = youtube;
        this.queryPackBuilder = queryPackBuilder;
        this.relevanceGate = relevanceGate;
        this.sampler = sampler;
        this.classifier = classifier;
        this.metricsService = metricsService;
        this.alertService = alertService;
        this.maxQueriesPerRun = maxQueriesPerRun;
        this.videosPerQuery = videosPerQuery;
        this.commentVideosPerRun = commentVideosPerRun;
        this.commentsPerVideo = commentsPerVideo;
        this.sampleCapPerRun = sampleCapPerRun;
    }

    public record IngestResult(String status, String detail, int queriesRun, int videosSeen,
                               int videosAccepted, int videosReview, int snapshotsWritten,
                               int commentsSeen, int commentsKept, int duplicatesRemoved,
                               int classified, int alertsCreated) {
        static IngestResult disabled(String detail) {
            return new IngestResult("DISABLED", detail, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0);
        }
    }

    @Transactional
    public IngestResult ingest(Long trackedMovieId) {
        BuzzTrackedMovie movie = trackedRepo.findById(trackedMovieId)
                .orElseThrow(() -> new IllegalArgumentException("tracked movie not found: " + trackedMovieId));
        if (!youtube.isEnabled()) {
            return IngestResult.disabled(
                    "YouTube Data API key not configured (set env YOUTUBE_API_KEY); ingest is disabled, no data fabricated.");
        }
        LocalDateTime now = LocalDateTime.now();

        // 1) Query pack: persist on first run so the studio can confirm/edit it.
        List<BuzzQuery> queries = queryRepo.findByTrackedMovieIdAndActiveTrueOrderByIdAsc(trackedMovieId);
        if (queries.isEmpty()) {
            for (QueryPackBuilder.QuerySpec spec : queryPackBuilder.build(movie)) {
                BuzzQuery q = new BuzzQuery();
                q.setTrackedMovieId(trackedMovieId);
                q.setQueryText(spec.queryText());
                q.setQueryKind(spec.queryKind());
                q.setActive(true);
                queries.add(queryRepo.save(q));
            }
        }

        // 2) Search + relevance gate + upsert channel/video.
        int queriesRun = 0, videosSeen = 0, accepted = 0, review = 0;
        Map<String, BuzzSourceVideo> acceptedVideos = new LinkedHashMap<>();
        for (BuzzQuery query : queries.stream().limit(maxQueriesPerRun).toList()) {
            List<YouTubeBuzzClient.VideoHit> hits = youtube.searchVideos(query.getQueryText(), videosPerQuery);
            queriesRun++;
            query.setLastRunAt(now);
            query.setLastResultCount(hits.size());
            queryRepo.save(query);
            for (YouTubeBuzzClient.VideoHit hit : hits) {
                videosSeen++;
                RelevanceGate.Decision decision = relevanceGate.evaluate(
                        hit.title(), hit.description(), hit.channelTitle(), movie);
                if (decision.status() == RelevanceGate.Status.REJECT) continue;

                BuzzSourceChannel channel = upsertChannel(trackedMovieId, hit, now);
                BuzzSourceVideo video = videoRepo
                        .findByTrackedMovieIdAndYoutubeVideoId(trackedMovieId, hit.youtubeVideoId())
                        .orElseGet(BuzzSourceVideo::new);
                video.setTrackedMovieId(trackedMovieId);
                video.setSourceChannelId(channel.getId());
                video.setYoutubeVideoId(hit.youtubeVideoId());
                video.setYoutubeChannelId(hit.youtubeChannelId());
                video.setTitle(truncate(hit.title(), 500));
                video.setDescription(truncate(hit.description(), 4000));
                video.setChannelTitle(truncate(hit.channelTitle(), 255));
                video.setPublishedAt(hit.publishedAt());
                video.setVideoKind(query.getQueryKind());
                video.setRelevanceStatus(decision.status().name());
                video.setRelevanceScore(decision.score());
                video.setRelevanceReason(truncate(decision.reason(), 500));
                video.setDiscoveredViaQueryId(query.getId());
                video.setApiMethod("search.list");
                video.setFetchedAt(now);
                video.setQuotaCost(0); // search bucket, not units
                video.setRetentionClass("METADATA_30D");
                video = videoRepo.save(video);
                if (decision.status() == RelevanceGate.Status.ACCEPT) {
                    accepted++;
                    acceptedVideos.put(video.getYoutubeVideoId(), video);
                } else {
                    review++;
                }
            }
        }

        // 3) Stats snapshots (append-only) for accepted videos.
        int snapshots = 0;
        Map<String, Long> viewsByVideo = new LinkedHashMap<>();
        if (!acceptedVideos.isEmpty()) {
            for (YouTubeBuzzClient.VideoStats stats
                    : youtube.videoStats(new ArrayList<>(acceptedVideos.keySet()))) {
                BuzzSourceVideo video = acceptedVideos.get(stats.youtubeVideoId());
                if (video == null) continue;
                BuzzVideoSnapshot snap = new BuzzVideoSnapshot();
                snap.setTrackedMovieId(trackedMovieId);
                snap.setSourceVideoId(video.getId());
                snap.setCapturedAt(now);
                snap.setViewCount(stats.viewCount());
                snap.setLikeCount(stats.likeCount());
                snap.setCommentCount(stats.commentCount());
                snap.setApiMethod("videos.list");
                snap.setFetchedAt(now);
                snap.setQuotaCost(1);
                snap.setRetentionClass("DERIVED_AGGREGATE");
                snapshotRepo.save(snap);
                snapshots++;
                if (stats.viewCount() != null) viewsByVideo.put(stats.youtubeVideoId(), stats.viewCount());
            }
        }

        // 4) Stratified comment sampling on the highest-view accepted videos.
        List<BuzzSourceVideo> commentTargets = acceptedVideos.values().stream()
                .sorted(Comparator.comparingLong(
                        (BuzzSourceVideo v) -> viewsByVideo.getOrDefault(v.getYoutubeVideoId(), 0L)).reversed())
                .limit(commentVideosPerRun)
                .toList();
        List<CommentSampler.RawComment> raw = new ArrayList<>();
        for (BuzzSourceVideo video : commentTargets) {
            for (String order : List.of("relevance", "time")) {
                for (YouTubeBuzzClient.CommentHit c
                        : youtube.commentThreads(video.getYoutubeVideoId(), order, commentsPerVideo)) {
                    raw.add(new CommentSampler.RawComment(c.youtubeCommentId(), video.getId(),
                            c.authorDisplayName(), c.text(), c.likeCount(), c.publishedAt(), order));
                }
            }
        }
        CommentSampler.SampleResult sampled = sampler.sample(raw, commentsPerVideo, sampleCapPerRun);

        // 5) Persist new samples with lineage + 30-day retention.
        List<BuzzCommentSample> savedSamples = new ArrayList<>();
        for (CommentSampler.RawComment c : sampled.kept()) {
            if (sampleRepo.existsByYoutubeCommentId(c.youtubeCommentId())) continue;
            BuzzCommentSample s = new BuzzCommentSample();
            s.setTrackedMovieId(trackedMovieId);
            s.setSourceVideoId(c.sourceVideoId());
            s.setYoutubeCommentId(c.youtubeCommentId());
            s.setAuthorDisplayName(truncate(c.authorDisplayName(), 255));
            s.setTextContent(truncate(c.text(), 4000));
            s.setLikeCount(c.likeCount());
            s.setPublishedAt(c.publishedAt());
            s.setSampleOrder(c.sampleOrder());
            s.setTextHash(CommentSampler.textHash(c.text()));
            s.setDuplicate(false);
            s.setRetentionExpiresAt(now.plusDays(COMMENT_RETENTION_DAYS));
            s.setTextPurged(false);
            s.setApiMethod("commentThreads.list");
            s.setFetchedAt(now);
            s.setQuotaCost(1);
            s.setRetentionClass("COMMENT_TEXT_30D");
            savedSamples.add(sampleRepo.save(s));
        }

        // 6) Classify the new samples (batch 50/request, capped).
        int classified = 0;
        if (!savedSamples.isEmpty()) {
            List<BuzzClassifier.CommentInput> inputs = savedSamples.stream()
                    .map(s -> new BuzzClassifier.CommentInput(s.getId(), s.getTextContent()))
                    .toList();
            var ctx = new BuzzClassifier.MovieContext(
                    movie.getTitleEn(), movie.getHeroName(), movie.getDirectorName());
            for (BuzzClassifier.Classification c : classifier.classify(inputs, ctx)) {
                BuzzCommentClassification row = new BuzzCommentClassification();
                row.setCommentSampleId(c.commentSampleId());
                row.setTrackedMovieId(trackedMovieId);
                row.setSentiment(c.sentiment());
                row.setIntensity(c.intensity());
                row.setAspectsCsv(String.join(",", c.aspects()));
                row.setIntent(c.intent());
                row.setSarcasm(c.sarcasm());
                row.setFanWar(c.fanWar());
                row.setSpoiler(c.spoiler());
                row.setAbuse(c.abuse());
                row.setRelevance(c.relevance());
                row.setLanguage(c.language());
                row.setConfidence(c.confidence());
                row.setModelName(c.modelName());
                row.setPromptVersion(c.promptVersion());
                row.setClassifierKind(c.classifierKind());
                row.setNotes(truncate(c.notes(), 500));
                row.setClassifiedAt(now);
                classificationRepo.save(row);
                classified++;
            }
        }

        // 7) Daily aggregate + alerts from computed numbers only.
        metricsService.refreshDailyAgg(trackedMovieId, LocalDate.now());
        int alerts = alertService.evaluate(trackedMovieId).size();

        log.info("Buzz ingest movie={} queries={} accepted={} review={} samples={} classified={}",
                trackedMovieId, queriesRun, accepted, review, savedSamples.size(), classified);
        return new IngestResult("OK",
                "Ingest complete. Sentiment label: visible-comment sentiment (uncertain excluded from headline).",
                queriesRun, videosSeen, accepted, review, snapshots,
                sampled.totalSeen(), savedSamples.size(), sampled.duplicatesRemoved(),
                classified, alerts);
    }

    private BuzzSourceChannel upsertChannel(Long trackedMovieId, YouTubeBuzzClient.VideoHit hit,
                                            LocalDateTime now) {
        if (hit.youtubeChannelId() == null) {
            BuzzSourceChannel unknown = new BuzzSourceChannel();
            unknown.setTrackedMovieId(trackedMovieId);
            unknown.setYoutubeChannelId("unknown");
            unknown.setChannelTitle(hit.channelTitle());
            unknown.setSeeded(false);
            return channelRepo.findByTrackedMovieIdAndYoutubeChannelId(trackedMovieId, "unknown")
                    .orElseGet(() -> channelRepo.save(unknown));
        }
        BuzzSourceChannel channel = channelRepo
                .findByTrackedMovieIdAndYoutubeChannelId(trackedMovieId, hit.youtubeChannelId())
                .orElseGet(BuzzSourceChannel::new);
        channel.setTrackedMovieId(trackedMovieId);
        channel.setYoutubeChannelId(hit.youtubeChannelId());
        channel.setChannelTitle(truncate(hit.channelTitle(), 255));
        if (channel.getSeeded() == null) channel.setSeeded(false);
        channel.setApiMethod("search.list");
        channel.setFetchedAt(now);
        channel.setQuotaCost(0);
        channel.setRetentionClass("METADATA_30D");
        return channelRepo.save(channel);
    }

    private static String truncate(String s, int max) {
        if (s == null) return null;
        return s.length() <= max ? s : s.substring(0, max);
    }

    /** Query pack preview without spending quota (studio confirmation step). */
    public List<String> previewQueryPack(BuzzTrackedMovie movie) {
        return queryPackBuilder.build(movie).stream()
                .map(QueryPackBuilder.QuerySpec::queryText)
                .collect(Collectors.toList());
    }
}
