package com.mopo.service;

import com.mopo.entity.FanFavorite;
import com.mopo.entity.FanWatchlist;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieReview;
import com.mopo.repository.CatalogContextRepository;
import com.mopo.repository.FanFavoriteRepository;
import com.mopo.repository.FanWatchlistRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.MovieReviewRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.sql.Date;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Retrieval/grounding layer for every B2C AI feature (personalized review,
 * spoiler check, mood journey). Added Dec 11, 2026 after code inspection showed
 * the AI prompts carried almost no real data: the personalized review sent a
 * numeric userId plus TMDB fields, the spoiler check sent title+genre, and the
 * mood journey sent mood text only and let the model invent films.
 *
 * <h2>Licensing segregation (hard rule)</h2>
 * TMDB's free API terms ban AI/ML use of TMDB data, so NOTHING TMDB-sourced
 * may enter a prompt or an embedding: no overview/description, tagline, poster,
 * TMDB rating/popularity, and no director/cast/genre facts taken from TMDB
 * columns. This service is the single choke point that enforces that. It only
 * ever hands callers:
 * <ul>
 *   <li>{@code contextText} — the catalog context record, built exclusively
 *       from CC0 sources (Wikidata) and/or user-generated / MOPO-owned
 *       content, and additionally license-checked here before use;</li>
 *   <li>minimal identifying facts (title + release year);</li>
 *   <li>the requesting user's own activity (favorites, watchlist, their
 *       ratings and review excerpts) — user-generated data.</li>
 * </ul>
 * For a display-tier TMDB-only movie with no context record yet, callers get an
 * empty context and must instruct the model not to invent plot details; the
 * grounding then comes from the user's taste data + title/year alone.
 * Internal retrieval filters (e.g. matching the genre column to find mood
 * candidates) never surface their values into a prompt.
 *
 * <h2>pgvector retrieval</h2>
 * Migration V45 created {@code movie_embedding}; V46 adds the pgvector
 * {@code embedding_vector} column when the extension is available (guarded —
 * a missing extension never breaks boot). Retrieval prefers cosine similarity
 * over embeddings of {@code contextText} ONLY (never TMDB fields), tier-filtered:
 * display-only for recommendations/mood, display+context_only for factual/
 * spoiler grounding, hidden never. When embeddings/extension are absent or a
 * vector query fails, retrieval falls back cleanly to the keyword queries.
 * {@link #generateEmbeddingsBatch} is the batched, resumable, hash-checked
 * backfill job; it is disabled by default (no spend) and supports dry-run.
 */
@Service
public class CatalogContextService {

    private static final Logger log = LoggerFactory.getLogger(CatalogContextService.class);

    static final int MAX_CONTEXT_CHARS = 1500;
    static final int MAX_SNIPPET_CHARS = 400;
    private static final int MAX_FAVORITES = 10;
    private static final int MAX_WATCHLIST = 10;
    private static final int MAX_RATINGS = 10;
    private static final int MAX_REVIEW_EXCERPTS = 3;
    private static final int MAX_REVIEW_EXCERPT_CHARS = 120;

    /** Licenses whose text may enter prompts/embeddings. Anything else is refused. */
    private static final Set<String> AI_SAFE_LICENSE_MARKERS =
            Set.of("cc0", "public domain", "user", "mopo");

    /** MOPO is Telugu-first: mood/recommendation retrieval defaults to Telugu. */
    static final String DEFAULT_LANGUAGE = "te";
    /** Below this many language-filtered candidates, retrieval relaxes the filter. */
    static final int MIN_LANGUAGE_POOL = 5;

    private static final Map<String, String> LANGUAGE_CODES = Map.of(
            "telugu", "te", "hindi", "hi", "english", "en",
            "tamil", "ta", "kannada", "kn", "malayalam", "ml");

    /**
     * Stated language preference (name or ISO code) to catalog
     * {@code original_language} code. No/unknown preference defaults to
     * Telugu — the Dec 11, 2026 bug was mood journeys returning English seed
     * films because no language filter existed at all.
     */
    static String languageCode(String languagePreference) {
        if (languagePreference == null || languagePreference.isBlank()) {
            return DEFAULT_LANGUAGE;
        }
        String key = languagePreference.trim().toLowerCase(Locale.ROOT);
        if (LANGUAGE_CODES.containsValue(key)) {
            return key;
        }
        return LANGUAGE_CODES.getOrDefault(key, DEFAULT_LANGUAGE);
    }

    private final CatalogContextRepository catalogContextRepository;
    private final MovieRepository movieRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;
    private final MovieReviewRepository movieReviewRepository;
    private final EmbeddingProvider embeddingProvider;

    /** Hard cap on embedding API calls per job run (quota/cost guardrail). */
    @Value("${mopo.ai.embeddings.max-per-run:100}")
    private int embeddingsMaxPerRun;

    public CatalogContextService(CatalogContextRepository catalogContextRepository,
                                 MovieRepository movieRepository,
                                 FanFavoriteRepository fanFavoriteRepository,
                                 FanWatchlistRepository fanWatchlistRepository,
                                 MovieReviewRepository movieReviewRepository,
                                 EmbeddingProvider embeddingProvider) {
        this.catalogContextRepository = catalogContextRepository;
        this.movieRepository = movieRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
        this.movieReviewRepository = movieReviewRepository;
        this.embeddingProvider = embeddingProvider;
    }

    /** A retrieved catalog candidate: only AI-safe fields, safe to prompt with. */
    public record Candidate(Long movieId, String title, Integer year, String contextSnippet) {
        /** Minimal identifying label, e.g. "RRR (2022)". */
        public String label() {
            return year != null ? title + " (" + year + ")" : title;
        }
    }

    /**
     * The CC0/user context block for a movie, or "" when the movie has no
     * context record (typical for display-tier TMDB-only rows until the
     * Wikidata pipeline enriches them), when its license is not AI-safe, or
     * when the catalog columns do not exist yet in this environment.
     */
    public String contextForMovie(Movie movie) {
        if (movie == null || movie.getId() == null) {
            return "";
        }
        try {
            List<Object[]> rows = catalogContextRepository.findContextByMovieId(movie.getId());
            if (rows.isEmpty()) {
                return "";
            }
            Object[] row = rows.get(0);
            String contextText = asString(row[0]);
            String license = asString(row[1]);
            if (contextText == null || contextText.isBlank() || !isAiSafeLicense(license)) {
                return "";
            }
            return truncate(contextText.trim(), MAX_CONTEXT_CHARS);
        } catch (Exception e) {
            // Pre-migration environment (columns absent) or transient DB issue:
            // grounding degrades to title/year + user taste, never to TMDB text.
            log.debug("Catalog context unavailable for movie {}: {}", movie.getId(), e.getMessage());
            return "";
        }
    }

    /** Minimal identifying label for prompts: title + year, nothing TMDB-sourced. */
    public String identify(Movie movie) {
        if (movie == null) {
            return "Unknown movie";
        }
        Integer year = movie.getReleaseDate() != null ? movie.getReleaseDate().getYear() : null;
        return year != null ? movie.getTitle() + " (" + year + ")" : movie.getTitle();
    }

    /**
     * Display-tier candidates for a set of mood/genre keywords, best catalog
     * quality first, de-duplicated, capped at {@code limit}. Recommendations
     * must only ever come from this display-tier set — context_only rows exist
     * to ground the AI, not to be recommended. Falls back to the legacy genre
     * finder (title/year only in the result) when the catalog columns are not
     * present yet.
     */
    public List<Candidate> retrieveCandidates(List<String> genreKeywords, int limit) {
        return retrieveCandidates(genreKeywords, limit, DEFAULT_LANGUAGE);
    }

    /**
     * As above, restricted to one {@code original_language} (null = no
     * restriction). When the language-filtered pool is too small to build a
     * journey from (&lt; {@link #MIN_LANGUAGE_POOL}), the filter is relaxed and
     * unfiltered candidates are merged in AFTER the language matches, so a
     * thin language catalog degrades gracefully instead of returning nothing.
     */
    public List<Candidate> retrieveCandidates(List<String> genreKeywords, int limit, String language) {
        Map<Long, Candidate> byId = new LinkedHashMap<>();
        collectGenreCandidates(byId, genreKeywords, limit, language);
        if (language != null && byId.size() < MIN_LANGUAGE_POOL) {
            collectGenreCandidates(byId, genreKeywords, limit, null);
        }
        return new ArrayList<>(byId.values());
    }

    private void collectGenreCandidates(Map<Long, Candidate> byId, List<String> genreKeywords,
                                        int limit, String language) {
        if (genreKeywords != null) {
            for (String keyword : genreKeywords) {
                if (byId.size() >= limit) {
                    break;
                }
                for (Candidate c : queryCandidates(
                        () -> catalogContextRepository.findDisplayCandidatesByGenre(keyword, language, limit),
                        () -> legacyGenreCandidates(keyword, language))) {
                    byId.putIfAbsent(c.movieId(), c);
                    if (byId.size() >= limit) {
                        break;
                    }
                }
            }
        }
        if (byId.size() < limit) {
            // Backfill with top display-tier titles so a journey can always be built.
            for (Candidate c : queryCandidates(
                    () -> catalogContextRepository.findTopDisplayCandidates(language, limit),
                    () -> legacyTopCandidates(language))) {
                byId.putIfAbsent(c.movieId(), c);
                if (byId.size() >= limit) {
                    break;
                }
            }
        }
    }

    /**
     * Keyword retrieval over licensed text (title/aliases/contextText) within a
     * visibility tier ("display" or "context_only"; anything else is treated as
     * "display" so hidden rows can never be retrieved for AI features).
     */
    public List<Candidate> retrieveCandidates(String query, String tier, int limit) {
        if (query == null || query.isBlank()) {
            return List.of();
        }
        String safeTier = "context_only".equals(tier) ? "context_only" : "display";
        List<Candidate> results = queryCandidates(
                () -> catalogContextRepository.searchContextByKeyword(query.trim(), safeTier, limit),
                () -> legacyTitleCandidates(query.trim()));
        return results.size() > limit ? results.subList(0, limit) : results;
    }

    /**
     * The user's actual taste, from their own activity only: favorite and
     * watchlist titles, their star ratings, the genres those choices cluster
     * in, and short excerpts of their own (non-spoiler) reviews. Returns ""
     * when the user has no activity yet — callers must then say so in the
     * prompt instead of pretending to personalize.
     */
    public String tasteProfile(Long userId) {
        if (userId == null) {
            return "";
        }
        List<String> favorites = new ArrayList<>();
        List<String> watchlist = new ArrayList<>();
        List<String> ratings = new ArrayList<>();
        List<String> excerpts = new ArrayList<>();
        Map<String, Integer> genreCounts = new LinkedHashMap<>();

        try {
            for (FanFavorite fav : fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(userId)) {
                if (fav.getMovie() == null) continue;
                countGenres(genreCounts, fav.getMovie());
                if (favorites.size() < MAX_FAVORITES) favorites.add(identify(fav.getMovie()));
            }
        } catch (Exception e) {
            log.debug("Favorites unavailable for taste profile {}: {}", userId, e.getMessage());
        }
        try {
            for (FanWatchlist item : fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(userId)) {
                if (item.getMovie() == null) continue;
                if (watchlist.size() < MAX_WATCHLIST) watchlist.add(identify(item.getMovie()));
            }
        } catch (Exception e) {
            log.debug("Watchlist unavailable for taste profile {}: {}", userId, e.getMessage());
        }
        try {
            for (MovieReview review : movieReviewRepository.findByUserIdOrderByCreatedAtDesc(userId)) {
                if (review.getMovie() == null) continue;
                countGenres(genreCounts, review.getMovie());
                if (review.getRating() != null && ratings.size() < MAX_RATINGS) {
                    ratings.add(identify(review.getMovie()) + ": " + review.getRating() + "/5");
                }
                if (!review.isSpoiler() && review.getReviewText() != null
                        && !review.getReviewText().isBlank()
                        && excerpts.size() < MAX_REVIEW_EXCERPTS) {
                    excerpts.add("\"" + truncate(review.getReviewText().trim(), MAX_REVIEW_EXCERPT_CHARS)
                            + "\" (on " + identify(review.getMovie()) + ")");
                }
            }
        } catch (Exception e) {
            log.debug("Reviews unavailable for taste profile {}: {}", userId, e.getMessage());
        }

        if (favorites.isEmpty() && watchlist.isEmpty() && ratings.isEmpty()) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        if (!favorites.isEmpty()) {
            sb.append("Favorite films: ").append(String.join(", ", favorites)).append('\n');
        }
        if (!ratings.isEmpty()) {
            sb.append("Their ratings: ").append(String.join("; ", ratings)).append('\n');
        }
        if (!watchlist.isEmpty()) {
            sb.append("On their watchlist: ").append(String.join(", ", watchlist)).append('\n');
        }
        List<String> topGenres = genreCounts.entrySet().stream()
                .sorted(Map.Entry.comparingByValue(Comparator.reverseOrder()))
                .limit(5)
                .map(Map.Entry::getKey)
                .toList();
        if (!topGenres.isEmpty()) {
            // Genre labels of the user's OWN picks: a summary of user activity,
            // not catalog copy lifted into the prompt.
            sb.append("Genres they gravitate to: ").append(String.join(", ", topGenres)).append('\n');
        }
        if (!excerpts.isEmpty()) {
            sb.append("In their own words: ").append(String.join(" ", excerpts)).append('\n');
        }
        return sb.toString().trim();
    }

    /**
     * Vector-similarity retrieval over contextText embeddings, with keyword
     * fallback. {@code displayOnly=true} for recommendations/mood (context_only
     * rows must never be recommended); {@code false} for factual/spoiler
     * grounding (display + context_only, hidden always excluded).
     *
     * <p>Any failure — provider disabled, no embeddings yet, pgvector
     * extension/column absent, query error — returns the keyword-retrieval
     * result instead. This method never throws.
     */
    public List<Candidate> retrieveSimilar(String queryText, boolean displayOnly, int limit) {
        if (queryText == null || queryText.isBlank() || limit <= 0) {
            return List.of();
        }
        List<Candidate> vectorResults = vectorRetrieve(queryText, displayOnly, limit, null);
        if (!vectorResults.isEmpty()) {
            return vectorResults;
        }
        if (displayOnly) {
            return retrieveCandidates(queryText, "display", limit);
        }
        // Factual/spoiler fallback searches both visible tiers (never hidden).
        Map<Long, Candidate> byId = new LinkedHashMap<>();
        for (Candidate c : retrieveCandidates(queryText, "display", limit)) {
            byId.putIfAbsent(c.movieId(), c);
        }
        for (Candidate c : retrieveCandidates(queryText, "context_only", limit)) {
            byId.putIfAbsent(c.movieId(), c);
            if (byId.size() >= limit) break;
        }
        return new ArrayList<>(byId.values());
    }

    /**
     * Mood candidates: vector similarity on the mood text (display tier only)
     * merged ahead of genre-keyword candidates, de-duplicated, capped. Either
     * source alone is enough; both failing yields an empty list and the caller
     * degrades to its heuristic.
     */
    public List<Candidate> retrieveCandidatesForMood(String moodText, List<String> genreKeywords, int limit) {
        return retrieveCandidatesForMood(moodText, genreKeywords, limit, null);
    }

    /**
     * Mood candidates in the user's language: explicit preference honored,
     * no preference defaults to Telugu (MOPO is Telugu-first). Vector and
     * genre retrieval are both language-filtered; the filter relaxes only
     * when the filtered pool is too small (see
     * {@link #retrieveCandidates(List, int, String)}).
     */
    public List<Candidate> retrieveCandidatesForMood(String moodText, List<String> genreKeywords,
                                                     int limit, String languagePreference) {
        String language = languageCode(languagePreference);
        Map<Long, Candidate> byId = new LinkedHashMap<>();
        for (Candidate c : vectorRetrieve(moodText, true, limit, language)) {
            byId.putIfAbsent(c.movieId(), c);
        }
        if (byId.size() < limit) {
            for (Candidate c : retrieveCandidates(genreKeywords, limit, language)) {
                byId.putIfAbsent(c.movieId(), c);
                if (byId.size() >= limit) {
                    break;
                }
            }
        }
        if (byId.size() < MIN_LANGUAGE_POOL) {
            // Vector pool was language-thin and genre relax already applied;
            // last resort: unfiltered vector matches after language matches.
            for (Candidate c : vectorRetrieve(moodText, true, limit, null)) {
                byId.putIfAbsent(c.movieId(), c);
                if (byId.size() >= limit) {
                    break;
                }
            }
        }
        return new ArrayList<>(byId.values());
    }

    /** Pure vector path; empty on any unavailability/failure. Never throws. */
    private List<Candidate> vectorRetrieve(String queryText, boolean displayOnly, int limit, String language) {
        try {
            if (queryText == null || queryText.isBlank() || !embeddingProvider.isAvailable()) {
                return List.of();
            }
            Optional<float[]> queryVector = embeddingProvider.embed(queryText);
            if (queryVector.isEmpty()) {
                return List.of();
            }
            String literal = toVectorLiteral(queryVector.get());
            List<Object[]> rows = displayOnly
                    ? catalogContextRepository.findSimilarDisplayTier(literal, embeddingProvider.model(), language, limit)
                    : catalogContextRepository.findSimilarAllVisibleTiers(literal, embeddingProvider.model(), limit);
            List<Candidate> candidates = new ArrayList<>();
            for (Object[] row : rows) {
                Candidate c = toCandidate(row);
                if (c != null) {
                    candidates.add(c);
                }
            }
            return candidates;
        } catch (Exception e) {
            // Missing pgvector extension/column, no embeddings table yet, etc.
            log.debug("Vector retrieval unavailable ({}); keyword fallback applies", e.getMessage());
            return List.of();
        }
    }

    /** Outcome of one embedding-job run; {@code lastScannedMovieId} is the resume cursor. */
    public record EmbeddingRunReport(boolean dryRun, int scanned, int embedded, int skippedUnchanged,
                                     int skippedLicense, int failed, long lastScannedMovieId,
                                     String note) {
    }

    /**
     * Embedding backfill job: batched, resumable, content-hash checked.
     *
     * <ul>
     *   <li>Embeds ONLY license-checked {@code contextText} (CC0/user/MOPO) —
     *       never TMDB text. Rows whose recorded license is not AI-safe are
     *       skipped and counted.</li>
     *   <li>Skips rows whose stored SHA-256 content hash matches the current
     *       contextText (no API call, no spend).</li>
     *   <li>Guardrails: provider disabled by default
     *       ({@code mopo.ai.embeddings.enabled=false}); per-run API calls capped
     *       by {@code mopo.ai.embeddings.max-per-run} regardless of the
     *       requested limit; {@code dryRun} scans and reports without calling
     *       the provider or writing anything.</li>
     *   <li>Resumable: pass the previous report's {@code lastScannedMovieId}
     *       as {@code afterId} to continue where the last run stopped.</li>
     *   <li>Each row records model, model version, dimension, content hash and
     *       updated_at; the vector is stored both as TEXT JSON and, when the
     *       pgvector column exists, as a real vector.</li>
     * </ul>
     */
    public EmbeddingRunReport generateEmbeddingsBatch(int requestedLimit, long afterId, boolean dryRun) {
        int limit = Math.max(0, Math.min(requestedLimit, Math.max(1, embeddingsMaxPerRun)));
        if (!dryRun && !embeddingProvider.isAvailable()) {
            return new EmbeddingRunReport(false, 0, 0, 0, 0, 0, afterId,
                    "embedding provider unavailable (disabled or unconfigured); nothing embedded");
        }
        List<Object[]> rows;
        try {
            rows = catalogContextRepository.findEmbeddingCandidates(
                    embeddingProvider.model(), afterId, Math.max(limit, 1));
        } catch (Exception e) {
            return new EmbeddingRunReport(dryRun, 0, 0, 0, 0, 0, afterId,
                    "embedding candidates unavailable: " + e.getMessage());
        }
        int scanned = 0, embedded = 0, skippedUnchanged = 0, skippedLicense = 0, failed = 0;
        long cursor = afterId;
        for (Object[] row : rows) {
            if (embedded >= limit && !dryRun) {
                break;
            }
            long movieId = ((Number) row[0]).longValue();
            String contextText = asString(row[1]);
            String license = asString(row[2]);
            String storedHash = asString(row[3]);
            scanned++;
            cursor = movieId;
            if (contextText == null || contextText.isBlank() || !isAiSafeLicense(license)) {
                skippedLicense++;
                continue;
            }
            String hash = contentHash(contextText);
            if (hash.equals(storedHash)) {
                skippedUnchanged++;
                continue;
            }
            if (dryRun) {
                embedded++; // would-embed count; no provider call, no write
                continue;
            }
            Optional<float[]> vector = embeddingProvider.embed(truncate(contextText, MAX_CONTEXT_CHARS));
            if (vector.isEmpty()) {
                failed++;
                continue;
            }
            String json = toVectorLiteral(vector.get());
            try {
                try {
                    catalogContextRepository.upsertEmbeddingWithVector(movieId, embeddingProvider.model(),
                            embeddingProvider.modelVersion(), vector.get().length, json, hash);
                } catch (Exception vectorColumnAbsent) {
                    // No pgvector column in this environment: TEXT embedding is
                    // still stored so a later V46 backfill can populate vectors.
                    catalogContextRepository.upsertEmbeddingTextOnly(movieId, embeddingProvider.model(),
                            embeddingProvider.modelVersion(), vector.get().length, json, hash);
                }
                embedded++;
            } catch (Exception e) {
                log.warn("Storing embedding for movie {} failed: {}", movieId, e.getMessage());
                failed++;
            }
        }
        return new EmbeddingRunReport(dryRun, scanned, embedded, skippedUnchanged,
                skippedLicense, failed, cursor, dryRun ? "dry run: no provider calls, no writes" : "ok");
    }

    /** SHA-256 of the exact text that would be embedded; the unchanged-skip check. */
    static String contentHash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(text.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(String.format("%02x", b));
            }
            return sb.toString();
        } catch (Exception e) {
            throw new IllegalStateException("SHA-256 unavailable", e);
        }
    }

    /** pgvector text literal / JSON array form: "[0.1,-0.2,...]". */
    static String toVectorLiteral(float[] vector) {
        StringBuilder sb = new StringBuilder(vector.length * 8 + 2).append('[');
        for (int i = 0; i < vector.length; i++) {
            if (i > 0) sb.append(',');
            sb.append(String.format(Locale.ROOT, "%s", vector[i]));
        }
        return sb.append(']').toString();
    }

    // ─── internals ───

    private interface RowQuery {
        List<Object[]> run();
    }

    private interface CandidateFallback {
        List<Candidate> run();
    }

    /** Run a licensed-columns query; on any failure use the legacy fallback. */
    private List<Candidate> queryCandidates(RowQuery query, CandidateFallback fallback) {
        try {
            List<Candidate> candidates = new ArrayList<>();
            for (Object[] row : query.run()) {
                Candidate c = toCandidate(row);
                if (c != null) {
                    candidates.add(c);
                }
            }
            return candidates;
        } catch (Exception e) {
            log.debug("Catalog candidate query unavailable, using legacy fallback: {}", e.getMessage());
            try {
                return fallback.run();
            } catch (Exception fallbackError) {
                log.debug("Legacy candidate fallback failed: {}", fallbackError.getMessage());
                return List.of();
            }
        }
    }

    private Candidate toCandidate(Object[] row) {
        if (row == null || row.length < 5 || row[0] == null) {
            return null;
        }
        Long id = ((Number) row[0]).longValue();
        String title = asString(row[1]);
        Integer year = yearOf(row[2]);
        String context = asString(row[3]);
        String license = asString(row[4]);
        String snippet = (context != null && !context.isBlank() && isAiSafeLicense(license))
                ? truncate(context.trim(), MAX_SNIPPET_CHARS)
                : "";
        return new Candidate(id, title, year, snippet);
    }

    // Legacy fallbacks (pre-catalog-columns environments): title/year only,
    // never description/rating/director/cast/genre values.
    private List<Candidate> legacyGenreCandidates(String genreKeyword, String language) {
        return movieRepository.findByGenreContainingIgnoreCase(genreKeyword).stream()
                .filter(m -> language == null || language.equals(m.getOriginalLanguage()))
                .limit(50)
                .map(m -> new Candidate(m.getId(), m.getTitle(),
                        m.getReleaseDate() != null ? m.getReleaseDate().getYear() : null, ""))
                .toList();
    }

    private List<Candidate> legacyTopCandidates(String language) {
        return movieRepository.findAllByPopularity().stream()
                .filter(m -> language == null || language.equals(m.getOriginalLanguage()))
                .limit(50)
                .map(m -> new Candidate(m.getId(), m.getTitle(),
                        m.getReleaseDate() != null ? m.getReleaseDate().getYear() : null, ""))
                .toList();
    }

    private List<Candidate> legacyTitleCandidates(String query) {
        return movieRepository.findByTitleContainingIgnoreCase(query).stream()
                .limit(50)
                .map(m -> new Candidate(m.getId(), m.getTitle(),
                        m.getReleaseDate() != null ? m.getReleaseDate().getYear() : null, ""))
                .toList();
    }

    private void countGenres(Map<String, Integer> counts, Movie movie) {
        if (movie.getGenre() == null) {
            return;
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String g : movie.getGenre().split("[,/]")) {
            String genre = g.trim();
            if (!genre.isEmpty() && seen.add(genre.toLowerCase())) {
                counts.merge(genre, 1, Integer::sum);
            }
        }
    }

    /**
     * Defense in depth: contextText is CC0/user-only by construction, but if a
     * row's recorded license says otherwise (e.g. a future pipeline mistake),
     * refuse to prompt with it. A null license is accepted only because legacy
     * rows predate the column; the pipeline must stamp new rows.
     */
    static boolean isAiSafeLicense(String license) {
        if (license == null || license.isBlank()) {
            return true;
        }
        String lower = license.toLowerCase();
        return AI_SAFE_LICENSE_MARKERS.stream().anyMatch(lower::contains);
    }

    private static String asString(Object value) {
        return value != null ? value.toString() : null;
    }

    private static Integer yearOf(Object value) {
        if (value instanceof LocalDate d) return d.getYear();
        if (value instanceof Date d) return d.toLocalDate().getYear();
        if (value instanceof java.util.Date d) {
            return new Date(d.getTime()).toLocalDate().getYear();
        }
        if (value instanceof Number n) return n.intValue();
        return null;
    }

    static String truncate(String text, int maxChars) {
        return text.length() <= maxChars ? text : text.substring(0, maxChars) + "…";
    }
}
