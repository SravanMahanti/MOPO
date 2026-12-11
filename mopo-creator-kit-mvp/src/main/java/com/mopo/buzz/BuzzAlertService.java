package com.mopo.buzz;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Threshold alerts from the research design, each with its cause:
 * sentiment −8pts day/day (n≥500), negative share doubling, spoiler spike,
 * coordinated-looking (duplication) share &gt;15%. Velocity/competitor
 * alerts need baselines that only exist after days of snapshots — they are
 * deliberately not faked here. Alerts are deduped per type per 24h.
 * Language rule: "coordinated-looking", never an accusation.
 */
@Service
public class BuzzAlertService {

    private final BuzzDailyAggRepository dailyAggRepo;
    private final BuzzAlertRepository alertRepo;
    private final BuzzMetricsService metricsService;

    public BuzzAlertService(BuzzDailyAggRepository dailyAggRepo, BuzzAlertRepository alertRepo,
                            BuzzMetricsService metricsService) {
        this.dailyAggRepo = dailyAggRepo;
        this.alertRepo = alertRepo;
        this.metricsService = metricsService;
    }

    @Transactional
    public List<BuzzAlert> evaluate(Long trackedMovieId) {
        List<BuzzAlert> created = new ArrayList<>();
        LocalDate today = LocalDate.now();
        var todayAgg = dailyAggRepo.findByTrackedMovieIdAndAggDate(trackedMovieId, today);
        var yesterdayAgg = dailyAggRepo.findByTrackedMovieIdAndAggDate(trackedMovieId, today.minusDays(1));

        if (todayAgg.isPresent() && yesterdayAgg.isPresent()) {
            BuzzDailyAgg t = todayAgg.get();
            BuzzDailyAgg y = yesterdayAgg.get();
            int tHeadline = headline(t);
            int yHeadline = headline(y);
            if (tHeadline >= 500 && yHeadline >= 500) {
                double tPos = (double) t.getPositiveCount() / tHeadline;
                double yPos = (double) y.getPositiveCount() / yHeadline;
                if (yPos - tPos >= 0.08) {
                    created.add(maybeCreate(trackedMovieId, "SENTIMENT_DROP", "HIGH",
                            "Positive sentiment down " + Math.round((yPos - tPos) * 100) + " pts day/day",
                            "Positive share " + pct(yPos) + " -> " + pct(tPos)
                                    + " (n=" + tHeadline + " today, " + yHeadline + " yesterday).",
                            tPos, yPos - 0.08));
                }
                double tNeg = (double) t.getNegativeCount() / tHeadline;
                double yNeg = (double) y.getNegativeCount() / yHeadline;
                if (yNeg > 0 && tNeg >= 2 * yNeg && tNeg >= 0.10) {
                    created.add(maybeCreate(trackedMovieId, "NEGATIVE_DOUBLING", "HIGH",
                            "Negative share doubled day/day",
                            "Negative share " + pct(yNeg) + " -> " + pct(tNeg) + " (n=" + tHeadline + ").",
                            tNeg, 2 * yNeg));
                }
            }
            if (t.getSpoilerCount() >= 20 && t.getSpoilerCount() > 2 * Math.max(1, y.getSpoilerCount())) {
                created.add(maybeCreate(trackedMovieId, "SPOILER_SPIKE", "HIGH",
                        "Spoiler-flagged comments spiking",
                        t.getSpoilerCount() + " spoiler-flagged today vs " + y.getSpoilerCount()
                                + " yesterday. Counts only — spoiler text is never republished.",
                        (double) t.getSpoilerCount(), 2.0 * Math.max(1, y.getSpoilerCount())));
            }
        }

        BuzzMetricsService.Summary s = metricsService.summary(trackedMovieId, 1);
        if (s.duplicationRate() != null && s.duplicationRate() > 0.15 && s.sampleN() >= 100) {
            created.add(maybeCreate(trackedMovieId, "COORDINATED_LOOKING", "MEDIUM",
                    "Coordinated-looking share above 15%",
                    pct(s.duplicationRate()) + " of sampled comments are exact duplicates "
                            + "(copy-paste slogans counted once for sentiment).",
                    s.duplicationRate(), 0.15));
        }
        created.removeIf(a -> a == null);
        return created;
    }

    private BuzzAlert maybeCreate(Long trackedMovieId, String type, String severity,
                                  String title, String detail, Double metric, Double threshold) {
        if (alertRepo.existsByTrackedMovieIdAndAlertTypeAndCreatedAtAfter(
                trackedMovieId, type, LocalDateTime.now().minusHours(24))) {
            return null;
        }
        BuzzAlert a = new BuzzAlert();
        a.setTrackedMovieId(trackedMovieId);
        a.setAlertType(type);
        a.setSeverity(severity);
        a.setTitle(title);
        a.setDetail(detail);
        a.setMetricValue(metric);
        a.setThresholdValue(threshold);
        a.setAcknowledged(false);
        return alertRepo.save(a);
    }

    private static int headline(BuzzDailyAgg a) {
        return a.getPositiveCount() + a.getNegativeCount() + a.getNeutralCount();
    }

    static String pct(double share) {
        return Math.round(share * 100) + "%";
    }
}
