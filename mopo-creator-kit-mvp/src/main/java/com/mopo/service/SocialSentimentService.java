package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Optional;

/**
 * Uses an LLM (Claude) to analyze social media posts and produce
 * structured sentiment analysis for a movie.
 */
@Service
public class SocialSentimentService {

    private static final Logger logger = LoggerFactory.getLogger(SocialSentimentService.class);

    private final AiProviderService aiProviderService;
    private final ObjectMapper objectMapper;

    private static final String SYSTEM_PROMPT = """
            You are a film industry social media analyst. You will receive a batch of tweets \
            about a movie. Analyze the overall sentiment and key discussion themes.

            Respond ONLY with a valid JSON object (no markdown, no code fences) using this exact structure:
            {
              "positivePct": <integer 0-100>,
              "negativePct": <integer 0-100>,
              "neutralPct": <integer 0-100>,
              "overallSentiment": "<POSITIVE|MIXED|NEGATIVE>",
              "keyThemes": ["theme1", "theme2", "theme3"],
              "summary": "<2-3 sentence natural language summary of the social conversation>",
              "notableQuotes": ["<most liked/representative tweet excerpt>", "<another>"],
              "audienceEnthusiasm": "<HIGH|MODERATE|LOW>",
              "controversyLevel": "<NONE|LOW|MODERATE|HIGH>"
            }

            Rules:
            - positivePct + negativePct + neutralPct must equal 100
            - keyThemes should have 3-5 items
            - notableQuotes should have 1-3 items, each under 100 characters
            - summary should be specific to the movie and mention actual themes from the tweets
            - If tweets are too few or uninformative, still provide your best estimate
            """;

    public SocialSentimentService(AiProviderService aiProviderService, ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyze a list of tweet texts about a movie and return structured sentiment data.
     */
    public SentimentAnalysis analyzeSentiment(String movieTitle, List<String> tweetTexts) {
        if (tweetTexts == null || tweetTexts.isEmpty()) {
            logger.debug("No tweets to analyze for '{}'", movieTitle);
            return SentimentAnalysis.unknown();
        }

        int sampleSize = Math.min(tweetTexts.size(), 50);
        List<String> sample = tweetTexts.subList(0, sampleSize);

        StringBuilder userMessage = new StringBuilder();
        userMessage.append("Movie: ").append(movieTitle).append("\n\n");
        userMessage.append("Tweets (").append(sample.size()).append(" of ").append(tweetTexts.size()).append(" total):\n\n");

        for (int i = 0; i < sample.size(); i++) {
            String cleaned = sample.get(i)
                    .replaceAll("https?://\\S+", "")
                    .replaceAll("@\\w+", "")
                    .trim();
            if (!cleaned.isEmpty()) {
                userMessage.append(i + 1).append(". ").append(cleaned).append("\n");
            }
        }

        Optional<String> aiResponse = aiProviderService.sendMessage(SYSTEM_PROMPT, userMessage.toString());
        if (aiResponse.isEmpty()) {
            logger.warn("AI provider returned no response for sentiment analysis of '{}'", movieTitle);
            return SentimentAnalysis.unknown();
        }

        return parseAnalysis(aiResponse.get(), movieTitle);
    }

    private SentimentAnalysis parseAnalysis(String responseText, String movieTitle) {
        try {
            String json = responseText.trim();
            if (json.startsWith("```")) {
                json = json.replaceAll("```json\\s*", "").replaceAll("```\\s*$", "").trim();
            }

            JsonNode root = objectMapper.readTree(json);

            SentimentAnalysis analysis = new SentimentAnalysis();
            analysis.positivePct = root.path("positivePct").asInt(0);
            analysis.negativePct = root.path("negativePct").asInt(0);
            analysis.neutralPct = root.path("neutralPct").asInt(0);
            analysis.overallSentiment = root.path("overallSentiment").asText("MIXED");
            analysis.summary = root.path("summary").asText("");
            analysis.audienceEnthusiasm = root.path("audienceEnthusiasm").asText("MODERATE");
            analysis.controversyLevel = root.path("controversyLevel").asText("NONE");

            JsonNode themes = root.path("keyThemes");
            if (themes.isArray()) {
                analysis.keyThemes = new java.util.ArrayList<>();
                themes.forEach(t -> analysis.keyThemes.add(t.asText()));
            }

            JsonNode quotes = root.path("notableQuotes");
            if (quotes.isArray()) {
                analysis.notableQuotes = new java.util.ArrayList<>();
                quotes.forEach(q -> analysis.notableQuotes.add(q.asText()));
            }

            // Sanity: ensure percentages sum to 100
            int total = analysis.positivePct + analysis.negativePct + analysis.neutralPct;
            if (total != 100 && total > 0) {
                double scale = 100.0 / total;
                analysis.positivePct = (int) Math.round(analysis.positivePct * scale);
                analysis.negativePct = (int) Math.round(analysis.negativePct * scale);
                analysis.neutralPct = 100 - analysis.positivePct - analysis.negativePct;
            }

            analysis.analyzed = true;
            return analysis;

        } catch (Exception e) {
            logger.error("Failed to parse AI provider sentiment response for '{}': {}", movieTitle, e.getMessage());
            return SentimentAnalysis.unknown();
        }
    }

    // --- Public DTO ---

    public static class SentimentAnalysis {
        public boolean analyzed;
        public int positivePct;
        public int negativePct;
        public int neutralPct;
        public String overallSentiment;
        public String summary;
        public List<String> keyThemes = Collections.emptyList();
        public List<String> notableQuotes = Collections.emptyList();
        public String audienceEnthusiasm;
        public String controversyLevel;

        public static SentimentAnalysis unknown() {
            SentimentAnalysis a = new SentimentAnalysis();
            a.analyzed = false;
            a.overallSentiment = "UNKNOWN";
            a.summary = "Sentiment analysis unavailable — AI provider not configured or returned no data.";
            return a;
        }

        public boolean isAnalyzed() { return analyzed; }
        public int getPositivePct() { return positivePct; }
        public int getNegativePct() { return negativePct; }
        public int getNeutralPct() { return neutralPct; }
        public String getOverallSentiment() { return overallSentiment; }
        public String getSummary() { return summary; }
        public List<String> getKeyThemes() { return keyThemes; }
        public List<String> getNotableQuotes() { return notableQuotes; }
        public String getAudienceEnthusiasm() { return audienceEnthusiasm; }
        public String getControversyLevel() { return controversyLevel; }

        public String getSentimentLabel() {
            return positivePct + "% Positive, " + negativePct + "% Negative, " + neutralPct + "% Neutral";
        }

        public String getKeyThemesAsString() {
            if (keyThemes == null || keyThemes.isEmpty()) return "";
            return String.join(", ", keyThemes);
        }
    }
}
