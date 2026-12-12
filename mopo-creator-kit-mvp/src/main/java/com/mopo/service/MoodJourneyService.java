package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.MoodJourney;
import com.mopo.repository.MoodJourneyRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;

/**
 * AI Mood Journey Engine: generates personalized 3-5 film journeys based on user mood.
 *
 * <p>Grounding (Dec 11, 2026): real display-tier candidates are retrieved from
 * the catalog FIRST (pgvector similarity over CC0 contextText when embeddings
 * exist, else mood→genre keyword retrieval — see {@link CatalogContextService}).
 * The model only orders/explains those candidate IDs; every returned ID/title
 * is validated against the candidate set, invented films are dropped, and gaps
 * are backfilled from candidates. With AI unavailable the journey is simply
 * the candidate list with generic reasons. The model can no longer invent
 * films, and no TMDB text/rating is ever prompted (TMDB free API bans AI/ML
 * use); candidate facts come from CC0 context snippets + title/year.
 *
 * <p>Voice/story input (Dec 11, 2026): the mood text may be a spoken-story
 * transcript (browser Web Speech API, editable by the user before submit) in
 * Telugu/English mix or another language, e.g. "my mood is bad, I recently
 * had a breakup, but I want a movie that makes me happy". It is parsed into a
 * structured {@link MoodIntent} (current mood, themes to avoid, desired
 * feeling, language/era/duration preferences) via the AI provider when
 * available, else an English + Telugu-transliteration keyword heuristic.
 * Retrieval is driven by the structured intent, not the raw story.
 *
 * <p>Privacy/retention: the raw story is processed transiently for this
 * request only. It is NOT persisted — {@code MoodJourney.moodDescription}
 * stores only the structured intent summary (e.g. "mood:sad desired:happy
 * avoid:romance"), so journey history never holds a personal disclosure.
 * Tone is warm and brief; no medical/therapy claims are made or allowed in
 * the acknowledgement (filtered, with a safe template fallback).
 *
 * <p>Phase 2 (recorded-audio transcription) is design-only, NOT enabled:
 * before any live endpoint, it needs explicit per-recording consent, no audio
 * storage (delete immediately after transcription), duration/size limits,
 * per-user quota + cost guardrails (Gemini audio is billed/quota'd), and
 * real-sample quality checks — Telugu transcription quality must be treated
 * as experimental until verified against provider docs and actual samples.
 * Browser speech recognition (phase 1) avoids all of that: free, on-device/
 * browser-side, transcript editable, no audio reaches MOPO.
 */
@Service
public class MoodJourneyService {

    private static final Logger log = LoggerFactory.getLogger(MoodJourneyService.class);

    private final AiProviderService aiProviderService;
    private final MoodJourneyRepository moodJourneyRepository;
    private final CatalogContextService catalogContextService;
    private final ObjectMapper objectMapper;

    static final int CANDIDATE_LIMIT = 15;
    static final int JOURNEY_SIZE = 5;
    static final int MIN_JOURNEY_SIZE = 3;

    /**
     * Structured intent parsed from a mood text / spoken-story transcript.
     * {@code avoidThemes} holds genre/theme words retrieval and ordering must
     * steer away from (e.g. "romance" after a breakup). Preferences are null
     * when not stated.
     */
    public record MoodIntent(String currentMood, List<String> avoidThemes, String desiredFeeling,
                             String languagePreference, String eraPreference,
                             Integer maxDurationMinutes, String acknowledgement) {
        /** Compact, disclosure-free summary — the only form ever persisted. */
        public String summary() {
            StringBuilder sb = new StringBuilder();
            if (currentMood != null) sb.append("mood:").append(currentMood).append(' ');
            if (desiredFeeling != null) sb.append("desired:").append(desiredFeeling).append(' ');
            if (avoidThemes != null && !avoidThemes.isEmpty()) {
                sb.append("avoid:").append(String.join(",", avoidThemes)).append(' ');
            }
            if (languagePreference != null) sb.append("lang:").append(languagePreference).append(' ');
            if (eraPreference != null) sb.append("era:").append(eraPreference).append(' ');
            if (maxDurationMinutes != null) sb.append("maxMinutes:").append(maxDurationMinutes);
            String out = sb.toString().trim();
            return out.isEmpty() ? "mood:unspecified" : out;
        }
    }

    /** Journey plus the intent/acknowledgement the API returns alongside the films. */
    public record JourneyResult(MoodJourney journey, MoodIntent intent,
                                List<Map<String, Object>> films) {
    }

    private static final Map<String, List<String>> MOOD_GENRE_MAP = Map.ofEntries(
            Map.entry("sad", Arrays.asList("drama", "romance")),
            Map.entry("lonely", Arrays.asList("drama", "romance")),
            Map.entry("melancholy", Arrays.asList("drama", "indie")),
            Map.entry("anxious", Arrays.asList("comedy", "animation")),
            Map.entry("stressed", Arrays.asList("comedy", "family")),
            Map.entry("calm", Arrays.asList("drama", "indie")),
            Map.entry("excited", Arrays.asList("action", "thriller", "adventure")),
            Map.entry("energetic", Arrays.asList("action", "comedy")),
            Map.entry("bored", Arrays.asList("thriller", "mystery", "sci-fi")),
            Map.entry("happy", Arrays.asList("comedy", "family", "animation")),
            Map.entry("inspired", Arrays.asList("biography", "drama", "documentary")),
            Map.entry("scared", Arrays.asList("horror", "thriller")),
            Map.entry("romantic", Arrays.asList("romance", "drama"))
    );

    public MoodJourneyService(AiProviderService aiProviderService,
                              MoodJourneyRepository moodJourneyRepository,
                              CatalogContextService catalogContextService,
                              ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.moodJourneyRepository = moodJourneyRepository;
        this.catalogContextService = catalogContextService;
        this.objectMapper = objectMapper;
    }

    /** Back-compat entry point; see {@link #generateJourneyWithIntent}. */
    public MoodJourney generateJourney(String moodDescription, Long userId) {
        return generateJourneyWithIntent(moodDescription, userId).journey();
    }

    /**
     * Generate a 3-5 film journey from mood text or a spoken-story transcript.
     * Intent is parsed first, candidates are retrieved from the catalog
     * (display tier only), and AI only orders/explains those candidates.
     * The raw story text is never persisted (see class javadoc).
     */
    public JourneyResult generateJourneyWithIntent(String moodText, Long userId) {
        MoodIntent intent = parseIntent(moodText);
        List<CatalogContextService.Candidate> candidates = retrieveCandidates(intent);
        List<Map<String, Object>> films = List.of();
        try {
            if (!candidates.isEmpty()) {
                Optional<String> aiResponse = generateJourneyWithAi(intent, candidates);
                if (aiResponse.isPresent()) {
                    films = validateAiFilms(aiResponse.get(), candidates);
                    if (films.isEmpty()) {
                        log.info("AI journey contained no valid candidate films; using candidate fallback");
                    }
                }
            }
        } catch (Exception e) {
            log.error("Error generating mood journey: {}", e.getMessage(), e);
        }
        if (films.isEmpty()) {
            films = candidateFallbackFilms(candidates, intent);
        }
        MoodJourney journey = saveJourney(intent.summary(), userId, films);
        return new JourneyResult(journey, intent, films);
    }

    /**
     * Parse mood/story text into structured intent: AI provider when
     * available, keyword heuristic otherwise (English + Telugu
     * transliteration). Never throws; worst case is a generic intent.
     */
    public MoodIntent parseIntent(String moodText) {
        if (moodText == null || moodText.isBlank()) {
            return new MoodIntent(null, List.of(), null, null, null, null,
                    defaultAcknowledgement(null, null));
        }
        try {
            Optional<String> aiResponse = parseIntentWithAi(moodText);
            if (aiResponse.isPresent()) {
                MoodIntent parsed = parseIntentJson(aiResponse.get());
                if (parsed != null) {
                    return parsed;
                }
            }
        } catch (Exception e) {
            log.debug("AI intent parse unavailable, using heuristic: {}", e.getMessage());
        }
        return parseIntentHeuristic(moodText);
    }

    private Optional<String> parseIntentWithAi(String moodText) {
        String systemPrompt = """
                You extract structured movie-watching intent from a user's mood description or spoken story transcript, which may mix Telugu (transliterated or script), English, or other languages.
                Rules:
                - Do not diagnose or make medical/therapy claims. The acknowledgement must be warm, brief (1 sentence), and make no promise that a film will fix anything.
                - avoidThemes: genres/themes the user wants to steer away from (infer gently: e.g. a recent breakup + wanting to feel happy implies avoiding sad romance).
                - Only set a preference field when the user actually stated it; otherwise null.
                Your response MUST be valid JSON with this exact structure:
                {
                  "currentMood": "sad|lonely|stressed|anxious|bored|tired|angry|happy|excited|romantic|calm|other",
                  "avoidThemes": ["romance"],
                  "desiredFeeling": "happy|relaxed|uplifted|inspired|thrilled|romantic|catharsis|calm|other",
                  "languagePreference": "telugu|hindi|english|tamil|kannada|malayalam|null",
                  "eraPreference": "classic|90s|2000s|new|null",
                  "maxDurationMinutes": 120,
                  "acknowledgement": "one warm sentence"
                }""";
        String userMessage = "User said: \"" + moodText.trim() + "\"\nExtract the structured intent.";
        return aiProviderService.sendMessageCheap(systemPrompt, userMessage);
    }

    private MoodIntent parseIntentJson(String aiResponse) {
        try {
            var data = objectMapper.readValue(aiResponse, Map.class);
            List<String> avoid = new ArrayList<>();
            if (data.get("avoidThemes") instanceof List<?> rawAvoid) {
                for (Object item : rawAvoid) {
                    if (item instanceof String theme && !theme.isBlank() && avoid.size() < 5) {
                        avoid.add(theme.trim().toLowerCase());
                    }
                }
            }
            String currentMood = asNonBlank(data.get("currentMood"), null);
            String desired = asNonBlank(data.get("desiredFeeling"), null);
            Integer maxMinutes = data.get("maxDurationMinutes") instanceof Number n
                    ? n.intValue() : null;
            return new MoodIntent(
                    currentMood, avoid, desired,
                    asNonBlank(data.get("languagePreference"), null),
                    asNonBlank(data.get("eraPreference"), null),
                    maxMinutes,
                    safeAcknowledgement(asNonBlank(data.get("acknowledgement"), null),
                            currentMood, desired));
        } catch (Exception e) {
            log.debug("Could not parse AI intent JSON: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Keyword fallback: English + Telugu transliteration. Covers the common
     * story shapes (breakup→happy, stressed→relax, bored→thrill, code-switch
     * like "mood bagaledu, navvukovali") without any AI call.
     */
    MoodIntent parseIntentHeuristic(String moodText) {
        String t = " " + moodText.toLowerCase() + " ";

        String currentMood = firstMatch(t, new String[][]{
                {"sad", "sad", "bad mood", "feeling low", "down", "breakup", "break up", "broke up",
                        "badha", "badhaga", "mood bagaledu", "mood bagoledu", "bagaledu", "edupu"},
                {"lonely", "lonely", "alone", "ontari", "ontariga"},
                {"stressed", "stressed", "stress", "tension", "pressure"},
                {"anxious", "anxious", "anxiety", "bayam", "bhayam"},
                {"bored", "bored", "boring", "bore kodtundi", "bore koduthundi", "bore"},
                {"tired", "tired", "exhausted", "alisipoyanu", "alasi poyanu"},
                {"angry", "angry", "anger", "kopam", "frustrated"},
                {"happy", "happy", "santosham", "santhosham", "great mood"},
                {"excited", "excited", "energetic", "full energy"},
                {"romantic", "romantic", "prema", "love mood"},
                {"calm", "calm", "peaceful", "prashantham"},
        });

        String desired = firstMatch(t, new String[][]{
                {"happy", "make me happy", "makes me happy", "feel happy", "happy movie", "happy ga",
                        "navvukovali", "navvali", "navvu", "comedy", "funny", "santosham ga"},
                {"relaxed", "relax", "chill", "prashantham ga", "calm down", "light movie", "light ga"},
                {"uplifted", "uplift", "feel better", "mood change", "cheer up", "better ga"},
                {"inspired", "inspire", "inspired", "motivate", "motivation", "sphurthi"},
                {"thrilled", "thrill", "exciting", "action", "adventure"},
                {"romantic", "romantic movie", "love story", "prema katha"},
                {"catharsis", "cry", "edavali", "emotional ga"},
                {"calm", "peaceful movie", "slow movie"},
        });
        // A sad/breakup story asking for happiness is the canonical case:
        // desired feeling wins over current mood for retrieval (below).
        if (desired == null && ("sad".equals(currentMood) || "lonely".equals(currentMood))) {
            desired = "uplifted";
        }

        List<String> avoid = new ArrayList<>();
        boolean breakup = containsAny(t, "breakup", "break up", "broke up", "vidipoyam", "vidipoyanu");
        if (breakup || containsAny(t, "no romance", "romance vaddu", "romance voddu",
                "no love story", "sad romance")) {
            avoid.add("romance");
        }
        if (breakup || containsAny(t, "no sad", "sad vaddu", "sad movies vaddu", "no crying")) {
            avoid.add("sad");
        }
        if (containsAny(t, "no horror", "horror vaddu", "horror voddu", "no scary")) {
            avoid.add("horror");
        }
        if (containsAny(t, "no violence", "violence vaddu", "no action")) {
            avoid.add("violence");
        }

        String language = firstMatch(t, new String[][]{
                {"telugu", "telugu movie", "telugu cinema", "tollywood"},
                {"hindi", "hindi movie", "bollywood"},
                {"english", "english movie", "hollywood"},
                {"tamil", "tamil movie", "kollywood"},
                {"kannada", "kannada movie"},
                {"malayalam", "malayalam movie"},
        });
        String era = firstMatch(t, new String[][]{
                {"classic", "classic", "old movie", "old movies", "pata cinema", "pata cinemalu", "black and white"},
                {"90s", "90s", "nineties"},
                {"new", "new movie", "latest", "kotha cinema", "recent movie"},
        });
        Integer maxMinutes = null;
        if (containsAny(t, "short movie", "short film", "chinna cinema")) {
            maxMinutes = 100;
        } else if (containsAny(t, "under 2 hours", "2 hours lopu", "two hours")) {
            maxMinutes = 120;
        } else if (containsAny(t, "90 minutes", "90 mins")) {
            maxMinutes = 90;
        }

        return new MoodIntent(currentMood, avoid, desired, language, era, maxMinutes,
                defaultAcknowledgement(currentMood, desired));
    }

    private static boolean containsAny(String text, String... needles) {
        for (String needle : needles) {
            if (text.contains(needle)) return true;
        }
        return false;
    }

    private static String firstMatch(String text, String[][] labelThenKeywords) {
        for (String[] row : labelThenKeywords) {
            for (int i = 1; i < row.length; i++) {
                if (text.contains(row[i])) return row[0];
            }
        }
        return null;
    }

    /** Warm, brief, claim-free acknowledgement; AI text is filtered through here too. */
    static String safeAcknowledgement(String candidate, String currentMood, String desiredFeeling) {
        if (candidate == null || candidate.isBlank() || candidate.length() > 240) {
            return defaultAcknowledgement(currentMood, desiredFeeling);
        }
        String lower = candidate.toLowerCase();
        if (containsAny(lower, "therapy", "therapist", "heal", "cure", "treat", "diagnos",
                "depression", "anxiety disorder", "will fix", "make you better")) {
            return defaultAcknowledgement(currentMood, desiredFeeling);
        }
        return candidate.trim();
    }

    static String defaultAcknowledgement(String currentMood, String desiredFeeling) {
        if ("sad".equals(currentMood) || "lonely".equals(currentMood)) {
            return "Sorry you're going through a rough patch — here are a few films picked to lighten the mood.";
        }
        if ("stressed".equals(currentMood) || "anxious".equals(currentMood) || "tired".equals(currentMood)) {
            return "Sounds like a long day — here are some easy, feel-good picks to unwind with.";
        }
        if ("happy".equals(desiredFeeling)) {
            return "Love it — here are some films to keep that happy mood going.";
        }
        return "Got it — here are a few films matched to how you're feeling.";
    }

    /** Intent → display-tier candidates. Desired feeling drives genre choice; avoided genres are excluded. */
    private List<CatalogContextService.Candidate> retrieveCandidates(MoodIntent intent) {
        List<String> genres = genresForIntent(intent);
        // Vector query uses the structured intent, never the raw story.
        String vectorQuery = intent.summary().replace(':', ' ').replace(',', ' ');
        // Language preference drives retrieval (Telugu-first default inside);
        // before Dec 11, 2026 it was parsed but never used, so journeys
        // came back with English seed films.
        return catalogContextService.retrieveCandidatesForMood(
                vectorQuery, genres, CANDIDATE_LIMIT, intent.languagePreference());
    }

    static List<String> genresForIntent(MoodIntent intent) {
        List<String> genres = new ArrayList<>();
        String desired = intent.desiredFeeling();
        if (desired != null) {
            switch (desired) {
                case "happy" -> genres.addAll(List.of("comedy", "family", "animation"));
                case "relaxed", "calm" -> genres.addAll(List.of("comedy", "family", "drama"));
                case "uplifted" -> genres.addAll(List.of("comedy", "family", "drama"));
                case "inspired" -> genres.addAll(List.of("biography", "drama", "documentary"));
                case "thrilled" -> genres.addAll(List.of("action", "thriller", "adventure"));
                case "romantic" -> genres.addAll(List.of("romance", "drama"));
                case "catharsis" -> genres.addAll(List.of("drama", "romance"));
                default -> { /* fall through to current mood */ }
            }
        }
        if (genres.isEmpty() && intent.currentMood() != null) {
            genres.addAll(MOOD_GENRE_MAP.getOrDefault(intent.currentMood(), List.of()));
        }
        if (genres.isEmpty()) {
            genres.addAll(List.of("drama", "comedy"));
        }
        // Steer away from avoided themes: sad romance after a breakup means
        // no romance and no heavy drama in the candidate pool.
        List<String> avoid = intent.avoidThemes() != null ? intent.avoidThemes() : List.of();
        if (avoid.contains("romance")) {
            genres.remove("romance");
        }
        if (avoid.contains("sad")) {
            genres.remove("drama");
        }
        if (avoid.contains("horror")) {
            genres.remove("horror");
        }
        if (avoid.contains("violence")) {
            genres.remove("action");
            genres.remove("thriller");
        }
        if (genres.isEmpty()) {
            genres.add("comedy");
        }
        return genres;
    }

    /**
     * Ask AI (CHEAP tier) to order/explain the retrieved candidates. The model
     * is given candidate IDs and must choose only from them.
     */
    private Optional<String> generateJourneyWithAi(MoodIntent intent,
                                                   List<CatalogContextService.Candidate> candidates) {
        String systemPrompt = """
                You are a film therapist and mood curator. Build a 3-5 film emotional journey for someone feeling a specific mood.
                Grounding rules (strict):
                - Choose ONLY from the candidate films listed, by their exact movieId. Never invent or substitute a film.
                - Do not invent plot or cast details beyond a candidate's provided context snippet.
                - Each reason must tie the film to the user's desired feeling and respect their avoid list.
                - Warm tone; no medical or therapy claims, no promise a film will fix anything.
                Your response MUST be valid JSON with this exact structure:
                {
                  "films": [
                    {
                      "movieId": 123,
                      "title": "exact candidate title",
                      "reason": "why this movie helps with this mood",
                      "emotionalRole": "catharsis|comfort|uplift|validation|perspective"
                    }
                  ],
                  "arcExplanation": "overall emotional arc of the journey"
                }""";

        StringBuilder candidateList = new StringBuilder();
        for (CatalogContextService.Candidate c : candidates) {
            candidateList.append("- movieId ").append(c.movieId()).append(": ").append(c.label());
            if (!c.contextSnippet().isBlank()) {
                candidateList.append(" — ").append(c.contextSnippet());
            }
            candidateList.append('\n');
        }

        String userMessage = String.format("""
                User's current mood: %s
                They want to feel: %s
                Avoid these themes: %s
                Language (hard constraint): %s — every film you pick must be in this language; the candidate list is already filtered for it, do not substitute films in another language.
                Preferences (only if stated): era=%s, maxDurationMinutes=%s

                Candidate films (choose 3-5 of these, by movieId, in journey order):
                %s
                Create a film journey toward the desired feeling, respecting the avoid list.""",
                intent.currentMood(), intent.desiredFeeling(),
                intent.avoidThemes() == null || intent.avoidThemes().isEmpty()
                        ? "none" : String.join(", ", intent.avoidThemes()),
                intent.languagePreference() != null ? intent.languagePreference() : "telugu",
                intent.eraPreference(), intent.maxDurationMinutes(),
                candidateList.toString().trim());

        return aiProviderService.sendMessageCheap(systemPrompt, userMessage);
    }

    /**
     * Validate AI picks against the candidate set: unknown IDs/titles
     * (invented films) and duplicates are dropped; the journey is backfilled
     * from unused candidates up to {@link #MIN_JOURNEY_SIZE} (or candidate
     * count when smaller) and capped at {@link #JOURNEY_SIZE}.
     */
    List<Map<String, Object>> validateAiFilms(String aiResponse,
                                              List<CatalogContextService.Candidate> candidates) {
        Map<Long, CatalogContextService.Candidate> byId = new LinkedHashMap<>();
        Map<String, CatalogContextService.Candidate> byTitle = new LinkedHashMap<>();
        for (CatalogContextService.Candidate c : candidates) {
            byId.put(c.movieId(), c);
            byTitle.putIfAbsent(c.title().toLowerCase(), c);
        }

        List<Map<String, Object>> journeyFilms = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        try {
            var journeyData = objectMapper.readValue(aiResponse, Map.class);
            List<Map<String, Object>> films =
                    (List<Map<String, Object>>) journeyData.getOrDefault("films", List.of());
            for (Map<String, Object> film : films) {
                if (journeyFilms.size() >= JOURNEY_SIZE) {
                    break;
                }
                CatalogContextService.Candidate match = null;
                Object rawId = film.get("movieId");
                if (rawId instanceof Number n) {
                    match = byId.get(n.longValue());
                }
                if (match == null && film.get("title") instanceof String title) {
                    // Title-only pick is accepted only on an exact candidate match.
                    match = byTitle.get(title.trim().toLowerCase());
                }
                if (match == null) {
                    log.info("Dropping AI journey film not in candidate set: {}", film.get("title"));
                    continue;
                }
                if (!seen.add(match.movieId())) {
                    continue;
                }
                journeyFilms.add(journeyFilm(match,
                        asNonBlank(film.get("reason"), "A film that resonates with your mood"),
                        asNonBlank(film.get("emotionalRole"), "perspective"),
                        journeyFilms.size()));
            }
        } catch (Exception e) {
            log.error("Error parsing AI journey response: {}", e.getMessage());
            return List.of();
        }

        // Backfill from candidates so a partially-invented AI answer still
        // yields a full journey of real films.
        for (CatalogContextService.Candidate c : candidates) {
            if (journeyFilms.size() >= Math.min(MIN_JOURNEY_SIZE, candidates.size())) {
                break;
            }
            if (seen.add(c.movieId())) {
                journeyFilms.add(journeyFilm(c,
                        "A film that resonates with your mood", "perspective", journeyFilms.size()));
            }
        }
        return journeyFilms;
    }

    /** No-AI fallback: the retrieved candidates themselves, in retrieval order. */
    private List<Map<String, Object>> candidateFallbackFilms(
            List<CatalogContextService.Candidate> candidates, MoodIntent intent) {
        String reason = intent.desiredFeeling() != null
                ? "Picked to help you feel " + intent.desiredFeeling()
                        + (intent.avoidThemes() != null && !intent.avoidThemes().isEmpty()
                                ? ", steering clear of " + String.join(" and ", intent.avoidThemes())
                                : "")
                : "A film that resonates with your mood";
        List<Map<String, Object>> journeyFilms = new ArrayList<>();
        for (CatalogContextService.Candidate c : candidates) {
            if (journeyFilms.size() >= JOURNEY_SIZE) {
                break;
            }
            journeyFilms.add(journeyFilm(c, reason, "perspective", journeyFilms.size()));
        }
        return journeyFilms;
    }

    private Map<String, Object> journeyFilm(CatalogContextService.Candidate candidate,
                                            String reason, String emotionalRole, int orderIndex) {
        return Map.of(
                "movieId", candidate.movieId(),
                "title", candidate.title(),
                "reason", reason,
                "emotionalRole", emotionalRole,
                "orderIndex", orderIndex
        );
    }

    private static String asNonBlank(Object value, String fallback) {
        return value instanceof String s && !s.isBlank() ? s : fallback;
    }

    private MoodJourney saveJourney(String moodDescription, Long userId,
                                    List<Map<String, Object>> journeyFilms) {
        MoodJourney journey = new MoodJourney();
        journey.setUserId(userId);
        journey.setMoodDescription(moodDescription);
        journey.setFilmCount(journeyFilms.size());
        journey.setCreatedAt(LocalDateTime.now());
        try {
            journey.setJourneyJson(objectMapper.writeValueAsString(journeyFilms));
        } catch (Exception e) {
            log.error("Error serializing journey JSON: {}", e.getMessage());
            journey.setJourneyJson("[]");
        }
        return moodJourneyRepository.save(journey);
    }

    /**
     * Retrieve user's past journeys ordered by creation date.
     */
    public List<MoodJourney> getUserJourneys(Long userId) {
        return moodJourneyRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
