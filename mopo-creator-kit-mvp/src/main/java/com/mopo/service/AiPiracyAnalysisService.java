package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Classifies a candidate URL as piracy or not.
 *
 * <p><b>Primary path:</b> sends the URL metadata to Claude and parses a
 * structured JSON response with confidence, content type, risk level, and
 * a human-readable explanation.
 *
 * <p><b>Fallback path:</b> when Claude is not configured (or the call fails),
 * a local heuristic model based on domain reputation and keyword scoring
 * produces the same result shape. This keeps the app functional in demo or
 * offline mode.
 */
@Service
public class AiPiracyAnalysisService {

    private static final Logger log = LoggerFactory.getLogger(AiPiracyAnalysisService.class);

    private static final String SYSTEM_PROMPT = """
        You are an AI piracy-classification expert. You will be given metadata about a web page
        found in a Google search. Your job is to determine whether this page hosts or links to
        pirated movie content.

        Respond ONLY with a JSON object (no markdown fences, no commentary) with these fields:
        {
          "isPiracy": true/false,
          "confidenceScore": 0.0-1.0,
          "contentType": "TORRENT" | "STREAMING" | "DOWNLOAD" | "CAM_PRINT" | "LEGITIMATE",
          "riskLevel": "HIGH" | "MEDIUM" | "LOW" | "NONE",
          "analysisSummary": "1-2 sentence explanation of your reasoning"
        }

        Classification guidelines:
        - TORRENT: sites hosting .torrent files or magnet links (1337x, RARBG, YTS, PirateBay)
        - STREAMING: illegal free streaming sites (FMovies, 123movies, Putlocker, GoMovies)
        - DOWNLOAD: direct-download links via Mega, GDrive, MediaFire on piracy sites
        - CAM_PRINT: leaked cam/theatre recordings before official digital release
        - LEGITIMATE: official platforms (Netflix, Amazon, YouTube, IMDB, Wikipedia, Rotten Tomatoes, news sites)

        A page on Netflix, Amazon Prime, Hulu, Disney+, YouTube (official), IMDB, Wikipedia,
        Rotten Tomatoes, Metacritic, or a news/review site is LEGITIMATE with riskLevel NONE.
        """;

    private final AiProviderService aiProviderService;
    private final ObjectMapper objectMapper;

    public AiPiracyAnalysisService(AiProviderService aiProviderService, ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyse a candidate URL. Tries Claude first; falls back to local heuristics.
     */
    public AiAnalysisResult analyze(String url, String siteName, String pageTitle, String description) {
        AiAnalysisResult llmResult = tryLlmClassification(url, siteName, pageTitle, description);
        if (llmResult != null) {
            return llmResult;
        }

        return heuristicAnalyze(url, siteName, pageTitle, description);
    }

    // ------------------------------------------------------------------
    // LLM classification via Claude
    // ------------------------------------------------------------------

    private AiAnalysisResult tryLlmClassification(String url, String siteName,
                                                   String pageTitle, String description) {
        String userMessage = buildUserMessage(url, siteName, pageTitle, description);

        Optional<String> response;
        try {
            response = aiProviderService.sendMessage(SYSTEM_PROMPT, userMessage);
        } catch (Exception e) {
            log.warn("AI provider call failed during piracy analysis: {}", e.getMessage());
            return null;
        }

        if (response.isEmpty()) {
            return null;
        }

        return parseLlmResponse(response.get());
    }

    private String buildUserMessage(String url, String siteName, String pageTitle, String description) {
        StringBuilder sb = new StringBuilder("Classify this web page:\n\n");
        if (url != null)         sb.append("URL: ").append(url).append("\n");
        if (siteName != null)    sb.append("Site/Domain: ").append(siteName).append("\n");
        if (pageTitle != null)   sb.append("Page Title: ").append(pageTitle).append("\n");
        if (description != null) sb.append("Snippet/Description: ").append(description).append("\n");
        return sb.toString();
    }

    private AiAnalysisResult parseLlmResponse(String raw) {
        try {
            String cleaned = raw.strip();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceAll("^```[a-z]*\\s*", "").replaceAll("```\\s*$", "").strip();
            }

            JsonNode node = objectMapper.readTree(cleaned);

            boolean isPiracy      = node.path("isPiracy").asBoolean(true);
            double confidence     = node.path("confidenceScore").asDouble(0.5);
            String contentType    = node.path("contentType").asText("DOWNLOAD");
            String riskLevel      = node.path("riskLevel").asText("MEDIUM");
            String summary        = node.path("analysisSummary").asText("LLM classification completed.");

            if (!isPiracy) {
                riskLevel = "NONE";
                contentType = "LEGITIMATE";
            }

            confidence = Math.min(1.0, Math.max(0.0, confidence));

            return new AiAnalysisResult(confidence, contentType, riskLevel, summary, isPiracy);
        } catch (Exception e) {
            log.warn("Failed to parse Claude piracy-classification response: {}", e.getMessage());
            return null;
        }
    }

    // ------------------------------------------------------------------
    // Local heuristic fallback (offline / demo mode)
    // ------------------------------------------------------------------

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

    private static final String[] PIRACY_URL_KEYWORDS = {
        "torrent", "magnet", "download", "pirated", "leaked",
        "free-movie", "full-movie", "hd-download", "bluray", "dvdrip",
        "hdcam", "webrip", "camrip", "dvdscr", "brrip"
    };

    private static final String[] PIRACY_CONTENT_KEYWORDS = {
        "download", "torrent", "free watch", "full movie", "hd movie",
        "watch online", "streaming free", "pirated", "leaked", "cam print",
        "720p", "1080p", "4k download", "subtitle", "dual audio", "mkv",
        "free download", "direct link", "google drive", "mega link"
    };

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

    private static final String[] SUSPICIOUS_TLDS = {
        ".to", ".ws", ".mx", ".net", ".pw", ".cc", ".vc", ".in"
    };

    private static final double W_DOMAIN       = 0.70;
    private static final double W_URL_KEYWORDS = 0.10;
    private static final double W_TITLE_KW     = 0.10;
    private static final double W_DESC_KW      = 0.05;
    private static final double W_TLD          = 0.05;

    AiAnalysisResult heuristicAnalyze(String url, String siteName, String pageTitle, String description) {
        String normUrl   = norm(url);
        String normSite  = norm(siteName);
        String normTitle = norm(pageTitle);
        String normDesc  = norm(description);
        String combined  = normUrl + " " + normSite + " " + normTitle + " " + normDesc;

        double domainScore     = scoreDomain(normUrl, normSite);
        double urlKwScore      = scoreKeywords(normUrl, PIRACY_URL_KEYWORDS);
        double titleKwScore    = scoreKeywords(normTitle, PIRACY_CONTENT_KEYWORDS);
        double descKwScore     = scoreKeywords(normDesc, PIRACY_CONTENT_KEYWORDS);
        double tldScore        = scoreTld(normUrl);

        double confidence = (domainScore  * W_DOMAIN)
                          + (urlKwScore   * W_URL_KEYWORDS)
                          + (titleKwScore * W_TITLE_KW)
                          + (descKwScore  * W_DESC_KW)
                          + (tldScore     * W_TLD);
        confidence = Math.min(1.0, Math.max(0.0, confidence));

        String contentType = detectContentType(combined);
        String riskLevel   = classifyRisk(confidence);
        boolean isPiracy   = confidence >= 0.30;
        String summary     = buildSummary(confidence, contentType, riskLevel,
                                          domainScore, urlKwScore, titleKwScore);

        return new AiAnalysisResult(confidence, contentType, riskLevel, summary, isPiracy);
    }

    private double scoreDomain(String normUrl, String normSite) {
        for (String[] entry : DOMAIN_SCORES) {
            double score = Double.parseDouble(entry[1]);
            if (normUrl.contains(entry[0]) || normSite.contains(entry[0])) return score;
        }
        return 0.0;
    }

    private double scoreKeywords(String text, String[] keywords) {
        if (text.isEmpty()) return 0.0;
        int hits = 0;
        for (String kw : keywords) {
            if (text.contains(kw)) hits++;
        }
        return Math.min(1.0, hits / 3.0);
    }

    private double scoreTld(String normUrl) {
        for (String tld : SUSPICIOUS_TLDS) {
            if (normUrl.contains(tld)) return 0.7;
        }
        return 0.0;
    }

    private String detectContentType(String combined) {
        int t = countHits(combined, TORRENT_INDICATORS);
        int s = countHits(combined, STREAMING_INDICATORS);
        int d = countHits(combined, DOWNLOAD_INDICATORS);
        int c = countHits(combined, CAM_INDICATORS);
        int max = Math.max(Math.max(t, s), Math.max(d, c));
        if (max == 0)   return "DOWNLOAD";
        if (max == t)    return "TORRENT";
        if (max == s)    return "STREAMING";
        if (max == c)    return "CAM_PRINT";
        return "DOWNLOAD";
    }

    private int countHits(String text, String[] indicators) {
        int count = 0;
        for (String ind : indicators) { if (text.contains(ind)) count++; }
        return count;
    }

    private String classifyRisk(double confidence) {
        if (confidence >= 0.70) return "HIGH";
        if (confidence >= 0.40) return "MEDIUM";
        return "LOW";
    }

    private String buildSummary(double confidence, String contentType, String riskLevel,
                                double domainScore, double urlKwScore, double titleKwScore) {
        List<String> signals = new ArrayList<>();
        if (domainScore >= 0.80) signals.add("domain matched a known high-risk piracy site");
        else if (domainScore >= 0.50) signals.add("domain partially matched a known piracy site");
        if (urlKwScore >= 0.60) signals.add("URL contains multiple piracy-related path segments");
        else if (urlKwScore >= 0.30) signals.add("URL contains a piracy-related path segment");
        if (titleKwScore >= 0.60) signals.add("page title contains several piracy indicators");
        else if (titleKwScore >= 0.30) signals.add("page title contains a piracy keyword");

        String signalText = signals.isEmpty()
            ? "no dominant single signal, but overall pattern suggests piracy"
            : String.join("; ", signals);

        return String.format(
            "Heuristic model classified this as %s risk with %.0f%% confidence. "
            + "Detected content type: %s. Key signals: %s.",
            riskLevel, confidence * 100, contentType, signalText);
    }

    private String norm(String input) {
        return input == null ? "" : input.toLowerCase();
    }

    // ------------------------------------------------------------------
    // Result type
    // ------------------------------------------------------------------

    public static class AiAnalysisResult {

        private final double confidenceScore;
        private final String contentType;
        private final String riskLevel;
        private final String analysisSummary;
        private final boolean piracy;

        public AiAnalysisResult(double confidenceScore, String contentType,
                                String riskLevel, String analysisSummary, boolean piracy) {
            this.confidenceScore = confidenceScore;
            this.contentType     = contentType;
            this.riskLevel       = riskLevel;
            this.analysisSummary = analysisSummary;
            this.piracy          = piracy;
        }

        /** Backward-compatible constructor (assumes piracy = true). */
        public AiAnalysisResult(double confidenceScore, String contentType,
                                String riskLevel, String analysisSummary) {
            this(confidenceScore, contentType, riskLevel, analysisSummary, true);
        }

        public double getConfidenceScore()  { return confidenceScore; }
        public String getContentType()      { return contentType; }
        public String getRiskLevel()        { return riskLevel; }
        public String getAnalysisSummary()  { return analysisSummary; }
        public boolean isPiracy()           { return piracy; }
    }
}
