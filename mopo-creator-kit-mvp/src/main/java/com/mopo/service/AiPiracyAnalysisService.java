package com.mopo.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;

/**
 * AI-powered piracy analysis service.
 *
 * <p>Implements a weighted feature-scoring model that analyses URLs, page titles,
 * site names and descriptions to determine:
 * <ul>
 *   <li>A confidence score (0.0–1.0) representing piracy probability</li>
 *   <li>The most likely content type (TORRENT, STREAMING, DOWNLOAD, CAM_PRINT)</li>
 *   <li>A risk level (HIGH, MEDIUM, LOW)</li>
 *   <li>A human-readable AI analysis summary</li>
 * </ul>
 *
 * <p>Features used by the model:
 * <ol>
 *   <li>Domain reputation – known piracy domains receive a high base score</li>
 *   <li>URL path keyword analysis – piracy-specific path segments</li>
 *   <li>Page title keyword density – piracy signals in the page title</li>
 *   <li>Description keyword density – piracy signals in the description text</li>
 *   <li>Content-type signal detection – torrent / streaming / download / cam-print patterns</li>
 *   <li>TLD suspicion score – certain TLDs are over-represented in piracy sites</li>
 * </ol>
 */
@Service
public class AiPiracyAnalysisService {

    // -----------------------------------------------------------------------
    // Feature tables
    // -----------------------------------------------------------------------

    /** Known piracy domains with per-domain threat scores (0.0–1.0). */
    private static final String[][] DOMAIN_SCORES = {
        {"1337x",        "0.97"}, {"rarbg",         "0.97"},
        {"piratebay",    "0.97"}, {"yts",            "0.95"},
        {"tamilrockers", "0.95"}, {"movierulz",      "0.94"},
        {"filmyzilla",   "0.93"}, {"mp4moviez",      "0.92"},
        {"khatrimaza",   "0.92"}, {"worldfree4u",    "0.91"},
        {"bolly4u",      "0.90"}, {"fmovies",        "0.90"},
        {"123movies",    "0.89"}, {"putlocker",      "0.89"},
        {"gomovies",     "0.88"}, {"openload",       "0.87"},
        {"streamlord",   "0.86"}, {"solarmovie",     "0.85"},
        {"afdah",        "0.84"}, {"watchsomuch",    "0.83"}
    };

    /** URL / path keywords that strongly indicate piracy content. */
    private static final String[] PIRACY_URL_KEYWORDS = {
        "torrent", "magnet", "download", "pirated", "leaked",
        "free-movie", "full-movie", "hd-download", "bluray", "dvdrip",
        "hdcam", "webrip", "camrip", "dvdscr", "brrip"
    };

    /** Keywords found in page titles / descriptions that signal piracy. */
    private static final String[] PIRACY_CONTENT_KEYWORDS = {
        "download", "torrent", "free watch", "full movie", "hd movie",
        "watch online", "streaming free", "pirated", "leaked", "cam print",
        "720p", "1080p", "4k download", "subtitle", "dual audio", "mkv",
        "free download", "direct link", "google drive", "mega link"
    };

    // Content-type indicator groups
    private static final String[] TORRENT_INDICATORS   = {
        "torrent", "magnet", "seeds", "peers", "1337x", "rarbg", "yts", "leechers"
    };
    private static final String[] STREAMING_INDICATORS = {
        "watch", "stream", "play online", "episode", "fmovies", "putlocker",
        "gomovies", "123movies", "solarmovie", "watchsomuch"
    };
    private static final String[] DOWNLOAD_INDICATORS  = {
        "download", "direct link", "mega", "google drive", "gdrive",
        "filmyzilla", "mp4moviez", "khatrimaza", "worldfree4u", "bolly4u"
    };
    private static final String[] CAM_INDICATORS       = {
        "cam", "hdcam", "dvdscr", "ts print", "camrip", "hdts", "webrip",
        "tamilrockers", "movierulz", "leaked"
    };

    /** TLDs that appear disproportionately on piracy sites. */
    private static final String[] SUSPICIOUS_TLDS = {
        ".to", ".ws", ".mx", ".net", ".pw", ".cc", ".vc", ".in"
    };

    // -----------------------------------------------------------------------
    // Feature weights (must sum to 1.0)
    // -----------------------------------------------------------------------
    private static final double W_DOMAIN          = 0.70;
    private static final double W_URL_KEYWORDS    = 0.10;
    private static final double W_TITLE_KEYWORDS  = 0.10;
    private static final double W_DESC_KEYWORDS   = 0.05;
    private static final double W_TLD             = 0.05;

    // -----------------------------------------------------------------------
    // Public API
    // -----------------------------------------------------------------------

    /**
     * Analyses a detected URL and associated page metadata, returning a full
     * {@link AiAnalysisResult} that encapsulates the AI model's findings.
     *
     * @param url         the piracy-candidate URL (may be null)
     * @param siteName    the site/domain name (may be null)
     * @param pageTitle   the page title text (may be null)
     * @param description additional descriptive text (may be null)
     * @return a non-null {@link AiAnalysisResult}
     */
    public AiAnalysisResult analyze(String url, String siteName, String pageTitle, String description) {
        String normUrl   = normalise(url);
        String normSite  = normalise(siteName);
        String normTitle = normalise(pageTitle);
        String normDesc  = normalise(description);
        String combined  = normUrl + " " + normSite + " " + normTitle + " " + normDesc;

        double domainScore       = scoreDomain(normUrl, normSite);
        double urlKeywordScore   = scoreKeywords(normUrl, PIRACY_URL_KEYWORDS);
        double titleKeywordScore = scoreKeywords(normTitle, PIRACY_CONTENT_KEYWORDS);
        double descKeywordScore  = scoreKeywords(normDesc, PIRACY_CONTENT_KEYWORDS);
        double tldScore          = scoreTld(normUrl);

        double confidence = (domainScore       * W_DOMAIN)
                          + (urlKeywordScore   * W_URL_KEYWORDS)
                          + (titleKeywordScore * W_TITLE_KEYWORDS)
                          + (descKeywordScore  * W_DESC_KEYWORDS)
                          + (tldScore          * W_TLD);

        confidence = Math.min(1.0, Math.max(0.0, confidence));

        String contentType    = detectContentType(combined);
        String riskLevel      = classifyRisk(confidence);
        String analysisSummary = buildSummary(confidence, contentType, riskLevel,
                                              normUrl, domainScore, urlKeywordScore, titleKeywordScore);

        return new AiAnalysisResult(confidence, contentType, riskLevel, analysisSummary);
    }

    // -----------------------------------------------------------------------
    // Feature scoring helpers
    // -----------------------------------------------------------------------

    private double scoreDomain(String normUrl, String normSite) {
        for (String[] entry : DOMAIN_SCORES) {
            String domain = entry[0];
            double score  = Double.parseDouble(entry[1]);
            if (normUrl.contains(domain) || normSite.contains(domain)) {
                return score;
            }
        }
        return 0.0;
    }

    private double scoreKeywords(String text, String[] keywords) {
        if (text.isEmpty()) {
            return 0.0;
        }
        int hits = 0;
        for (String kw : keywords) {
            if (text.contains(kw)) {
                hits++;
            }
        }
        // Normalise: 3 or more hits → full score
        return Math.min(1.0, hits / 3.0);
    }

    private double scoreTld(String normUrl) {
        for (String tld : SUSPICIOUS_TLDS) {
            if (normUrl.contains(tld)) {
                return 0.7;
            }
        }
        return 0.0;
    }

    // -----------------------------------------------------------------------
    // Content-type detection
    // -----------------------------------------------------------------------

    private String detectContentType(String combined) {
        int torrentHits   = countHits(combined, TORRENT_INDICATORS);
        int streamingHits = countHits(combined, STREAMING_INDICATORS);
        int downloadHits  = countHits(combined, DOWNLOAD_INDICATORS);
        int camHits       = countHits(combined, CAM_INDICATORS);

        int max = Math.max(Math.max(torrentHits, streamingHits),
                           Math.max(downloadHits, camHits));

        if (max == 0)         return "DOWNLOAD";
        if (max == torrentHits)   return "TORRENT";
        if (max == streamingHits) return "STREAMING";
        if (max == camHits)       return "CAM_PRINT";
        return "DOWNLOAD";
    }

    private int countHits(String text, String[] indicators) {
        int count = 0;
        for (String ind : indicators) {
            if (text.contains(ind)) {
                count++;
            }
        }
        return count;
    }

    // -----------------------------------------------------------------------
    // Risk classification
    // -----------------------------------------------------------------------

    private String classifyRisk(double confidence) {
        if (confidence >= 0.70) return "HIGH";
        if (confidence >= 0.40) return "MEDIUM";
        return "LOW";
    }

    // -----------------------------------------------------------------------
    // Summary generation
    // -----------------------------------------------------------------------

    private String buildSummary(double confidence, String contentType, String riskLevel,
                                String normUrl, double domainScore,
                                double urlKeywordScore, double titleKeywordScore) {
        List<String> signals = new ArrayList<>();

        if (domainScore >= 0.80) {
            signals.add("domain matched a known high-risk piracy site");
        } else if (domainScore >= 0.50) {
            signals.add("domain partially matched a known piracy site");
        }

        if (urlKeywordScore >= 0.60) {
            signals.add("URL contains multiple piracy-related path segments");
        } else if (urlKeywordScore >= 0.30) {
            signals.add("URL contains a piracy-related path segment");
        }

        if (titleKeywordScore >= 0.60) {
            signals.add("page title contains several piracy indicators");
        } else if (titleKeywordScore >= 0.30) {
            signals.add("page title contains a piracy keyword");
        }

        String signalText = signals.isEmpty()
            ? "no dominant single signal, but overall pattern suggests piracy"
            : String.join("; ", signals);

        return String.format(
            "AI model classified this as %s risk with %.0f%% confidence. "
            + "Detected content type: %s. Key signals: %s.",
            riskLevel,
            confidence * 100,
            contentType,
            signalText
        );
    }

    // -----------------------------------------------------------------------
    // Utility
    // -----------------------------------------------------------------------

    private String normalise(String input) {
        return input == null ? "" : input.toLowerCase();
    }

    // -----------------------------------------------------------------------
    // Result type
    // -----------------------------------------------------------------------

    /**
     * Immutable result returned by {@link AiPiracyAnalysisService#analyze}.
     */
    public static class AiAnalysisResult {

        private final double confidenceScore;
        private final String contentType;
        private final String riskLevel;
        private final String analysisSummary;

        public AiAnalysisResult(double confidenceScore, String contentType,
                                String riskLevel, String analysisSummary) {
            this.confidenceScore  = confidenceScore;
            this.contentType      = contentType;
            this.riskLevel        = riskLevel;
            this.analysisSummary  = analysisSummary;
        }

        /** Piracy probability in [0.0, 1.0]. */
        public double getConfidenceScore()  { return confidenceScore; }

        /** One of TORRENT, STREAMING, DOWNLOAD, CAM_PRINT. */
        public String getContentType()      { return contentType; }

        /** One of HIGH, MEDIUM, LOW. */
        public String getRiskLevel()        { return riskLevel; }

        /** Human-readable explanation of the AI model's reasoning. */
        public String getAnalysisSummary()  { return analysisSummary; }
    }
}
