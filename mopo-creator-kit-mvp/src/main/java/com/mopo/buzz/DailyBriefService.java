package com.mopo.buzz;

import com.mopo.service.GeminiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.stream.Collectors;

/**
 * Daily one-page brief (research: verdict line → numbers with deltas/n →
 * top topics → risks → actions). Prose is written over aggregates ONLY:
 * Gemini, when configured, receives the computed numbers and is told to use
 * exactly those; the template fallback uses the same numbers. With no data
 * the brief says so — it never invents a verdict.
 */
@Service
public class DailyBriefService {

    private static final Logger log = LoggerFactory.getLogger(DailyBriefService.class);

    private final BuzzTrackedMovieRepository trackedRepo;
    private final BuzzBriefRepository briefRepo;
    private final BuzzMetricsService metricsService;
    private final GeminiService geminiService;

    public DailyBriefService(BuzzTrackedMovieRepository trackedRepo, BuzzBriefRepository briefRepo,
                             BuzzMetricsService metricsService, GeminiService geminiService) {
        this.trackedRepo = trackedRepo;
        this.briefRepo = briefRepo;
        this.metricsService = metricsService;
        this.geminiService = geminiService;
    }

    @Transactional
    public BuzzBrief generate(Long trackedMovieId, LocalDate date) {
        BuzzTrackedMovie movie = trackedRepo.findById(trackedMovieId)
                .orElseThrow(() -> new IllegalArgumentException("tracked movie not found: " + trackedMovieId));
        BuzzMetricsService.Summary s = metricsService.summary(trackedMovieId, 1);

        BuzzBrief brief = new BuzzBrief();
        brief.setTrackedMovieId(trackedMovieId);
        brief.setBriefDate(date);
        brief.setSampleN(s.sampleN());

        if (s.sampleN() == 0) {
            brief.setHeadline("No buzz data yet for " + movie.getTitleEn());
            brief.setBody("No sampled comments in the last 24 hours. "
                    + "Ingest has not run, the YouTube API key is not configured, or no videos "
                    + "passed the relevance gate yet. No sentiment verdict is shown without data.");
            brief.setGeneratedBy("TEMPLATE");
            return briefRepo.save(brief);
        }

        String facts = factsBlock(movie, s);
        String prose = null;
        String generatedBy = "TEMPLATE";
        if (geminiService != null && geminiService.isConfigured()) {
            try {
                var resp = geminiService.sendMessage(
                        "You write a one-page studio buzz brief from precomputed aggregates. "
                                + "Use ONLY the numbers given, exactly as given, including n and confidence intervals. "
                                + "Never invent or recompute a number. Label sentiment as visible-comment sentiment. "
                                + "Structure: verdict line, key numbers, top topics, risks, 2-3 suggested actions.",
                        facts);
                if (resp.isPresent() && !resp.get().isBlank()) {
                    prose = resp.get().trim();
                    generatedBy = "GEMINI";
                }
            } catch (Exception e) {
                log.warn("Daily brief Gemini prose failed, using template: {}", e.getMessage());
            }
        }
        brief.setHeadline(headline(movie, s));
        brief.setBody(prose != null ? prose : templateBody(movie, s, facts));
        brief.setGeneratedBy(generatedBy);
        return briefRepo.save(brief);
    }

    private String headline(BuzzTrackedMovie movie, BuzzMetricsService.Summary s) {
        if (s.positive().share() == null) {
            return movie.getTitleEn() + ": " + s.sampleN() + " comments sampled, sentiment not yet classifiable";
        }
        return movie.getTitleEn() + ": " + BuzzAlertService.pct(s.positive().share())
                + " positive visible-comment sentiment (n=" + s.headlineN() + ")";
    }

    private String factsBlock(BuzzTrackedMovie movie, BuzzMetricsService.Summary s) {
        StringBuilder sb = new StringBuilder();
        sb.append("Movie: ").append(movie.getTitleEn()).append("\n");
        sb.append("Window: last 24 hours. Sampled comments n=").append(s.sampleN())
                .append(", headline n (uncertain excluded)=").append(s.headlineN()).append("\n");
        appendShare(sb, "Positive", s.positive());
        appendShare(sb, "Negative", s.negative());
        appendShare(sb, "Neutral", s.neutral());
        appendShare(sb, "Uncertain (of sampled)", s.uncertain());
        sb.append("Fan-war flagged: ").append(s.fanWarCount())
                .append("; spoiler-flagged: ").append(s.spoilerCount()).append("\n");
        if (s.duplicationRate() != null) {
            sb.append("Duplication rate: ").append(BuzzAlertService.pct(s.duplicationRate())).append("\n");
        }
        sb.append("Tracked videos: ").append(s.videoCount());
        if (s.totalViews() != null) sb.append("; total views (latest snapshots): ").append(s.totalViews());
        if (s.viewsPerHour() != null) sb.append("; velocity: ").append(Math.round(s.viewsPerHour())).append(" views/hour");
        sb.append("\nTop aspects: ").append(s.aspectHeatmap().stream().limit(5)
                .map(a -> a.aspect() + " (" + a.mentions() + " mentions, " + a.positive()
                        + " pos / " + a.negative() + " neg)")
                .collect(Collectors.joining(", ")));
        return sb.toString();
    }

    private void appendShare(StringBuilder sb, String label, BuzzMetricsService.Share share) {
        if (share.share() == null) {
            sb.append(label).append(": no data\n");
        } else {
            sb.append(label).append(": ").append(BuzzAlertService.pct(share.share()))
                    .append(" (95% CI ").append(BuzzAlertService.pct(share.ciLow()))
                    .append("–").append(BuzzAlertService.pct(share.ciHigh()))
                    .append(", count=").append(share.count()).append(")\n");
        }
    }

    private String templateBody(BuzzTrackedMovie movie, BuzzMetricsService.Summary s, String facts) {
        return headline(movie, s) + "\n\n" + facts
                + "\n\nRisks: spoiler-flagged comments=" + s.spoilerCount()
                + "; fan-war flagged=" + s.fanWarCount()
                + (s.duplicationRate() != null && s.duplicationRate() > 0.15
                ? "; coordinated-looking duplication above 15%." : ".")
                + "\nSuggested actions: review top negative aspect, check spoiler sources, "
                + "consider promoting the best-performing asset.";
    }
}
