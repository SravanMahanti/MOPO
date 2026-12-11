package com.mopo.buzz;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * All buzz numbers are computed here from stored classifications/snapshots
 * (SQL/JPA aggregates) — never from an LLM. Every share carries its n and a
 * 95% Wilson confidence interval; with no data the shares are null (honest
 * empty state), never zero-filled mock numbers. Label for UI: "visible-
 * comment sentiment", not "audience sentiment" (research).
 */
@Service
public class BuzzMetricsService {

    private final BuzzCommentClassificationRepository classificationRepo;
    private final BuzzCommentSampleRepository sampleRepo;
    private final BuzzVideoSnapshotRepository snapshotRepo;
    private final BuzzSourceVideoRepository videoRepo;
    private final BuzzDailyAggRepository dailyAggRepo;

    public BuzzMetricsService(BuzzCommentClassificationRepository classificationRepo,
                              BuzzCommentSampleRepository sampleRepo,
                              BuzzVideoSnapshotRepository snapshotRepo,
                              BuzzSourceVideoRepository videoRepo,
                              BuzzDailyAggRepository dailyAggRepo) {
        this.classificationRepo = classificationRepo;
        this.sampleRepo = sampleRepo;
        this.snapshotRepo = snapshotRepo;
        this.videoRepo = videoRepo;
        this.dailyAggRepo = dailyAggRepo;
    }

    public record Share(int count, int n, Double share, Double ciLow, Double ciHigh) {
    }

    public record AspectHeat(String aspect, int mentions, int positive, int negative, int neutral) {
    }

    public record Summary(Long trackedMovieId, int windowDays, int sampleN, int headlineN,
                          Share positive, Share negative, Share neutral, Share uncertain,
                          int fanWarCount, int spoilerCount, Double duplicationRate,
                          long videoCount, Long totalViews, Double viewsPerHour,
                          List<AspectHeat> aspectHeatmap, String label) {
    }

    /** Wilson score interval for a binomial proportion (95%, z=1.96). */
    public static double[] wilsonInterval(int successes, int n) {
        if (n <= 0) return new double[]{0.0, 1.0};
        double z = 1.96;
        double p = (double) successes / n;
        double denom = 1 + z * z / n;
        double centre = (p + z * z / (2.0 * n)) / denom;
        double margin = (z / denom) * Math.sqrt(p * (1 - p) / n + z * z / (4.0 * n * n));
        return new double[]{Math.max(0.0, centre - margin), Math.min(1.0, centre + margin)};
    }

    static Share share(int count, int n) {
        if (n <= 0) return new Share(count, n, null, null, null);
        double[] ci = wilsonInterval(count, n);
        return new Share(count, n, (double) count / n, ci[0], ci[1]);
    }

    @Transactional(readOnly = true)
    public Summary summary(Long trackedMovieId, int windowDays) {
        int days = Math.max(1, Math.min(90, windowDays));
        LocalDateTime since = LocalDateTime.now().minusDays(days);
        List<BuzzCommentClassification> rows =
                classificationRepo.findByTrackedMovieIdAndClassifiedAtAfter(trackedMovieId, since);

        int pos = 0, neg = 0, neu = 0, unc = 0, fanWar = 0, spoiler = 0;
        Map<String, int[]> aspects = new LinkedHashMap<>(); // aspect -> [mentions,pos,neg,neu]
        for (BuzzCommentClassification r : rows) {
            switch (r.getSentiment() == null ? "uncertain" : r.getSentiment()) {
                case "positive" -> pos++;
                case "negative" -> neg++;
                case "neutral" -> neu++;
                default -> unc++;
            }
            if (Boolean.TRUE.equals(r.getFanWar())) fanWar++;
            if (Boolean.TRUE.equals(r.getSpoiler())) spoiler++;
            if (r.getAspectsCsv() != null) {
                for (String a : r.getAspectsCsv().split(",")) {
                    String aspect = a.trim();
                    if (aspect.isEmpty()) continue;
                    int[] c = aspects.computeIfAbsent(aspect, k -> new int[4]);
                    c[0]++;
                    if ("positive".equals(r.getSentiment())) c[1]++;
                    else if ("negative".equals(r.getSentiment())) c[2]++;
                    else if ("neutral".equals(r.getSentiment())) c[3]++;
                }
            }
        }
        int sampleN = rows.size();
        int headlineN = pos + neg + neu; // uncertain excluded from headline shares

        long sampled = sampleRepo.countByTrackedMovieIdAndFetchedAtAfter(trackedMovieId, since);
        long dupes = sampleRepo.countByTrackedMovieIdAndFetchedAtAfterAndDuplicateTrue(trackedMovieId, since);
        Double dupRate = sampled == 0 ? null : (double) dupes / sampled;

        // Velocity: latest snapshot per video vs the one before it.
        List<BuzzVideoSnapshot> snaps =
                snapshotRepo.findByTrackedMovieIdAndCapturedAtAfterOrderByCapturedAtAsc(trackedMovieId, since);
        Map<Long, BuzzVideoSnapshot> latest = new LinkedHashMap<>();
        Map<Long, BuzzVideoSnapshot> previous = new LinkedHashMap<>();
        for (BuzzVideoSnapshot s : snaps) {
            previous.put(s.getSourceVideoId(), latest.get(s.getSourceVideoId()));
            latest.put(s.getSourceVideoId(), s);
        }
        Long totalViews = null;
        Double viewsPerHour = null;
        if (!latest.isEmpty()) {
            long sum = 0;
            double vph = 0;
            boolean anyVph = false;
            for (Map.Entry<Long, BuzzVideoSnapshot> e : latest.entrySet()) {
                BuzzVideoSnapshot cur = e.getValue();
                if (cur.getViewCount() != null) sum += cur.getViewCount();
                BuzzVideoSnapshot prev = previous.get(e.getKey());
                if (prev != null && cur.getViewCount() != null && prev.getViewCount() != null
                        && cur.getCapturedAt() != null && prev.getCapturedAt() != null) {
                    double hours = java.time.Duration.between(prev.getCapturedAt(), cur.getCapturedAt())
                            .toMinutes() / 60.0;
                    if (hours > 0) {
                        vph += Math.max(0, cur.getViewCount() - prev.getViewCount()) / hours;
                        anyVph = true;
                    }
                }
            }
            totalViews = sum;
            viewsPerHour = anyVph ? vph : null;
        }

        List<AspectHeat> heat = aspects.entrySet().stream()
                .map(e -> new AspectHeat(e.getKey(), e.getValue()[0], e.getValue()[1],
                        e.getValue()[2], e.getValue()[3]))
                .sorted((a, b) -> Integer.compare(b.mentions(), a.mentions()))
                .toList();

        return new Summary(trackedMovieId, days, sampleN, headlineN,
                share(pos, headlineN), share(neg, headlineN), share(neu, headlineN),
                share(unc, sampleN), fanWar, spoiler, dupRate,
                videoRepo.countByTrackedMovieId(trackedMovieId), totalViews, viewsPerHour,
                heat, "visible-comment sentiment");
    }

    /** Recompute and upsert one day's aggregate row from stored rows. */
    @Transactional
    public BuzzDailyAgg refreshDailyAgg(Long trackedMovieId, LocalDate date) {
        LocalDateTime from = date.atStartOfDay();
        LocalDateTime to = date.plusDays(1).atStartOfDay();
        List<BuzzCommentClassification> rows =
                classificationRepo.findByTrackedMovieIdAndClassifiedAtBetween(trackedMovieId, from, to);
        BuzzDailyAgg agg = dailyAggRepo.findByTrackedMovieIdAndAggDate(trackedMovieId, date)
                .orElseGet(BuzzDailyAgg::new);
        agg.setTrackedMovieId(trackedMovieId);
        agg.setAggDate(date);
        agg.setSampleN(rows.size());
        agg.setPositiveCount((int) rows.stream().filter(r -> "positive".equals(r.getSentiment())).count());
        agg.setNegativeCount((int) rows.stream().filter(r -> "negative".equals(r.getSentiment())).count());
        agg.setNeutralCount((int) rows.stream().filter(r -> "neutral".equals(r.getSentiment())).count());
        agg.setUncertainCount((int) rows.stream().filter(r -> "uncertain".equals(r.getSentiment())).count());
        agg.setFanWarCount((int) rows.stream().filter(r -> Boolean.TRUE.equals(r.getFanWar())).count());
        agg.setSpoilerCount((int) rows.stream().filter(r -> Boolean.TRUE.equals(r.getSpoiler())).count());
        long sampled = sampleRepo.countByTrackedMovieIdAndFetchedAtAfter(trackedMovieId, from);
        long dupes = sampleRepo.countByTrackedMovieIdAndFetchedAtAfterAndDuplicateTrue(trackedMovieId, from);
        agg.setDuplicationRate(sampled == 0 ? null : (double) dupes / sampled);
        Summary s = summary(trackedMovieId, 1);
        agg.setTotalViews(s.totalViews());
        agg.setViewsPerHour(s.viewsPerHour());
        agg.setVideoCount((int) s.videoCount());
        return dailyAggRepo.save(agg);
    }
}
