package com.mopo.buzz;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.service.GeminiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Batch comment classification: ~50 comments per Gemini request, structured
 * JSON back (research pipeline). Gemini labels; it never computes numbers.
 *
 * <p>Guards: a conservative per-day request cap (free-tier Gemini is shared
 * with every other MOPO AI feature — one movie's classification alone can
 * crowd it out), low confidence (&lt; {@value #CONFIDENCE_FLOOR}) becomes
 * sentiment=uncertain and is excluded from headline shares, and when Gemini
 * is unavailable/exhausted/unparseable the heuristic lexicon routes only:
 * it fills language/aspect/spoiler/fan-war flags but its sentiment verdict
 * is stored as uncertain, because Roman-Telugu negation and sarcasm flip
 * lexicon hits (research). Accuracy on Telugu-English comments is
 * UNVERIFIED until the Phase 0 gold set is labelled.</p>
 */
@Component
public class BuzzClassifier {

    private static final Logger log = LoggerFactory.getLogger(BuzzClassifier.class);

    public static final String PROMPT_VERSION = "buzz-v1";
    public static final int BATCH_SIZE = 50;
    public static final double CONFIDENCE_FLOOR = 0.45;

    private static final Set<String> SENTIMENTS = Set.of("positive", "negative", "neutral", "uncertain");
    private static final Set<String> INTENTS = Set.of("watch", "avoid", "repeat", "wait_ott", "none");
    private static final Set<String> ASPECTS = Set.of("hero", "heroine", "music_bgm", "story",
            "comedy", "vfx", "direction", "runtime", "pricing", "other");

    private final GeminiService geminiService;
    private final ObjectMapper objectMapper;
    private final int maxRequestsPerDay;
    private final AtomicInteger requestsToday = new AtomicInteger();
    private volatile LocalDate counterDay = LocalDate.now();

    @Autowired
    public BuzzClassifier(GeminiService geminiService, ObjectMapper objectMapper,
                          @Value("${mopo.buzz.classifier.max-requests-per-day:20}") int maxRequestsPerDay) {
        this.geminiService = geminiService;
        this.objectMapper = objectMapper;
        this.maxRequestsPerDay = Math.max(0, maxRequestsPerDay);
    }

    public record CommentInput(Long commentSampleId, String text) {
    }

    public record MovieContext(String titleEn, String heroName, String directorName) {
    }

    public record Classification(Long commentSampleId, String sentiment, Double intensity,
                                 List<String> aspects, String intent, boolean sarcasm, boolean fanWar,
                                 boolean spoiler, boolean abuse, String relevance, String language,
                                 double confidence, String modelName, String promptVersion,
                                 String classifierKind, String notes) {
    }

    public List<Classification> classify(List<CommentInput> inputs, MovieContext ctx) {
        List<Classification> out = new ArrayList<>();
        if (inputs == null || inputs.isEmpty()) return out;
        for (int i = 0; i < inputs.size(); i += BATCH_SIZE) {
            List<CommentInput> batch = inputs.subList(i, Math.min(i + BATCH_SIZE, inputs.size()));
            out.addAll(classifyBatch(batch, ctx));
        }
        return out;
    }

    private List<Classification> classifyBatch(List<CommentInput> batch, MovieContext ctx) {
        if (geminiService != null && geminiService.isConfigured() && tryAcquireRequest()) {
            try {
                var response = geminiService.sendMessage(systemPrompt(ctx), userPrompt(batch));
                if (response.isPresent()) {
                    List<Classification> parsed = parseResponse(response.get(), batch);
                    if (parsed.size() == batch.size()) return parsed;
                    log.warn("Buzz classifier: parsed {}/{} rows, falling back to heuristic routing",
                            parsed.size(), batch.size());
                }
            } catch (Exception e) {
                log.warn("Buzz classifier Gemini call failed: {}", e.getMessage());
            }
        }
        List<Classification> out = new ArrayList<>();
        for (CommentInput in : batch) out.add(heuristic(in));
        return out;
    }

    private boolean tryAcquireRequest() {
        LocalDate today = LocalDate.now();
        if (!today.equals(counterDay)) {
            synchronized (this) {
                if (!today.equals(counterDay)) {
                    counterDay = today;
                    requestsToday.set(0);
                }
            }
        }
        while (true) {
            int cur = requestsToday.get();
            if (cur >= maxRequestsPerDay) return false;
            if (requestsToday.compareAndSet(cur, cur + 1)) return true;
        }
    }

    public int requestsUsedToday() {
        return requestsToday.get();
    }

    public int maxRequestsPerDay() {
        return maxRequestsPerDay;
    }

    // ---- Prompt -----------------------------------------------------------

    static String systemPrompt(MovieContext ctx) {
        return """
                You classify YouTube comments about the Telugu movie "%s" (hero: %s, director: %s).
                Comments mix English, Roman Telugu (Telugu written in Latin letters) and Telugu script.
                For EACH numbered comment return one JSON object. Reply with ONLY a JSON array, no prose.
                Fields: i (index), sentiment (positive|negative|neutral toward THIS movie),
                intensity (0..1), aspects (subset of hero,heroine,music_bgm,story,comedy,vfx,direction,runtime,pricing,other),
                intent (watch|avoid|repeat|wait_ott|none), sarcasm (bool), fan_war (bool: praising own hero by attacking a rival hero/fans — that is NOT movie sentiment, mark sentiment neutral unless the movie itself is judged),
                spoiler (bool: reveals plot/climax/twist), abuse (bool), relevance (relevant|off_topic|spam),
                language (english|roman_telugu|telugu|mixed|other), confidence (0..1).
                Examples:
                "BGM goosebumps ra, theatre lo arustunnaru" -> positive, aspects [music_bgm], roman_telugu.
                "Super flop avuthundi ani annaru, kani housefull" -> positive (mocking flop predictions), sarcasm false.
                "Wah, 3 hours runtime, nidra vachindi" -> negative, sarcasm true, aspects [runtime].
                "Mee hero ki acting radu, ma hero mass" -> fan_war true, sentiment neutral.
                "Climax twist enti ante..." -> spoiler true.
                "Ticket 500 rupees, OTT lo chusta" -> intent wait_ott, aspects [pricing].
                If unsure, lower confidence instead of guessing.""".formatted(
                nullTo(ctx.titleEn(), "unknown"), nullTo(ctx.heroName(), "unknown"),
                nullTo(ctx.directorName(), "unknown"));
    }

    static String userPrompt(List<CommentInput> batch) {
        StringBuilder sb = new StringBuilder("Classify these comments:\n");
        for (int i = 0; i < batch.size(); i++) {
            String text = batch.get(i).text() == null ? "" : batch.get(i).text();
            if (text.length() > 500) text = text.substring(0, 500);
            sb.append(i).append(": ").append(text.replace("\n", " ")).append("\n");
        }
        return sb.toString();
    }

    // ---- Parsing ----------------------------------------------------------

    /** Parse the model's JSON array; invalid rows are dropped (caller falls back). */
    List<Classification> parseResponse(String raw, List<CommentInput> batch) {
        List<Classification> out = new ArrayList<>();
        try {
            String json = raw.trim();
            int start = json.indexOf('[');
            int end = json.lastIndexOf(']');
            if (start < 0 || end <= start) return out;
            JsonNode arr = objectMapper.readTree(json.substring(start, end + 1));
            if (!arr.isArray()) return out;
            Map<Integer, JsonNode> byIndex = new LinkedHashMap<>();
            for (JsonNode row : arr) {
                if (row.has("i")) byIndex.put(row.path("i").asInt(-1), row);
            }
            for (int i = 0; i < batch.size(); i++) {
                JsonNode row = byIndex.get(i);
                if (row == null) continue;
                out.add(toClassification(batch.get(i).commentSampleId(), row));
            }
        } catch (Exception e) {
            log.warn("Buzz classifier JSON parse failed: {}", e.getMessage());
            return List.of();
        }
        return out;
    }

    private Classification toClassification(Long sampleId, JsonNode row) {
        String sentiment = lower(row.path("sentiment").asText("uncertain"));
        if (!SENTIMENTS.contains(sentiment)) sentiment = "uncertain";
        double confidence = clamp01(row.path("confidence").asDouble(0.0));
        String notes = null;
        if (confidence < CONFIDENCE_FLOOR && !"uncertain".equals(sentiment)) {
            notes = "low confidence (" + confidence + "); raw sentiment=" + sentiment;
            sentiment = "uncertain";
        }
        List<String> aspects = new ArrayList<>();
        for (JsonNode a : row.path("aspects")) {
            String v = lower(a.asText(""));
            if (ASPECTS.contains(v) && !aspects.contains(v)) aspects.add(v);
        }
        String intent = lower(row.path("intent").asText("none"));
        if (!INTENTS.contains(intent)) intent = "none";
        boolean fanWar = row.path("fan_war").asBoolean(false);
        if (fanWar && "positive".equals(sentiment)) {
            // Praising own hero by attacking a rival is not movie sentiment.
            notes = (notes == null ? "" : notes + "; ") + "fan-war praise neutralized";
            sentiment = "neutral";
        }
        return new Classification(sampleId, sentiment,
                row.has("intensity") ? clamp01(row.path("intensity").asDouble()) : null,
                aspects, intent,
                row.path("sarcasm").asBoolean(false), fanWar,
                row.path("spoiler").asBoolean(false), row.path("abuse").asBoolean(false),
                oneOf(lower(row.path("relevance").asText("relevant")),
                        Set.of("relevant", "off_topic", "spam"), "relevant"),
                oneOf(lower(row.path("language").asText("other")),
                        Set.of("english", "roman_telugu", "telugu", "mixed", "other"), "other"),
                confidence, "gemini", PROMPT_VERSION, "GEMINI", notes);
    }

    // ---- Heuristic routing fallback (never the sentiment verdict) ---------

    private static final Map<String, List<String>> ASPECT_KEYWORDS = Map.of(
            "music_bgm", List.of("bgm", "song", "music", "pata", "tune"),
            "comedy", List.of("comedy", "navvu", "funny", "hilarious"),
            "story", List.of("story", "katha", "screenplay", "plot"),
            "vfx", List.of("vfx", "cgi", "graphics"),
            "runtime", List.of("runtime", "hours", "lengthy", "drag", "slow"),
            "pricing", List.of("ticket", "price", "rupees", "rs.", "expensive"),
            "direction", List.of("direction", "director", "taking"),
            "heroine", List.of("heroine", "actress"));
    private static final List<String> SPOILER_WORDS = List.of(
            "climax", "twist", "ending", "spoiler", "dies", "chachipothadu", "leak");
    private static final List<String> FAN_WAR_WORDS = List.of(
            "haters", "mee hero", "ma hero", "fans war", "rival", "ne hero");
    private static final List<String> ROMAN_TELUGU_WORDS = List.of(
            "ra", "enti", "kuda", "chala", "bagundi", "super ga", "avuthundi",
            "chusta", "vachindi", "annaru", "ledu", "undhi", "undi");

    /** Lexicon routing only: flags/language/aspects, sentiment stays uncertain. */
    Classification heuristic(CommentInput in) {
        String text = in.text() == null ? "" : in.text();
        String low = " " + text.toLowerCase() + " ";
        List<String> aspects = new ArrayList<>();
        ASPECT_KEYWORDS.forEach((aspect, words) -> {
            if (words.stream().anyMatch(low::contains)) aspects.add(aspect);
        });
        boolean spoiler = SPOILER_WORDS.stream().anyMatch(low::contains);
        boolean fanWar = FAN_WAR_WORDS.stream().anyMatch(low::contains);
        String intent = low.contains("ott") ? "wait_ott"
                : (low.contains("repeat") || low.contains("again") || low.contains("malli")) ? "repeat"
                : (low.contains("skip") || low.contains("avoid") || low.contains("chudakandi")) ? "avoid"
                : (low.contains("watch") || low.contains("chusta") || low.contains("booked")) ? "watch"
                : "none";
        return new Classification(in.commentSampleId(), "uncertain", null, aspects, intent,
                false, fanWar, spoiler, false, "relevant", detectLanguage(text),
                0.30, "heuristic-lexicon", PROMPT_VERSION, "HEURISTIC",
                "Gemini unavailable/exhausted; lexicon routing only, no sentiment verdict");
    }

    static String detectLanguage(String text) {
        if (text == null || text.isBlank()) return "other";
        boolean teluguScript = text.chars().anyMatch(c -> c >= 0x0C00 && c <= 0x0C7F);
        String low = " " + text.toLowerCase() + " ";
        boolean romanTelugu = ROMAN_TELUGU_WORDS.stream().anyMatch(w -> low.contains(" " + w + " "));
        boolean latin = text.chars().anyMatch(c -> (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z'));
        if (teluguScript && latin) return "mixed";
        if (teluguScript) return "telugu";
        if (romanTelugu) return "roman_telugu";
        return latin ? "english" : "other";
    }

    private static double clamp01(double v) {
        return Math.max(0.0, Math.min(1.0, v));
    }

    private static String lower(String s) {
        return s == null ? "" : s.trim().toLowerCase();
    }

    private static String oneOf(String v, Set<String> allowed, String fallback) {
        return allowed.contains(v) ? v : fallback;
    }

    private static String nullTo(String s, String fallback) {
        return (s == null || s.isBlank()) ? fallback : s;
    }
}
