package com.mopo.service;

import com.mopo.dto.WikidataFilm;
import com.mopo.entity.Genre;
import com.mopo.entity.Language;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieExternalId;
import com.mopo.entity.MovieFieldSource;
import com.mopo.entity.MovieGenre;
import com.mopo.entity.MovieLanguage;
import com.mopo.entity.MoviePerson;
import com.mopo.entity.MovieVersion;
import com.mopo.entity.Person;
import com.mopo.repository.GenreRepository;
import com.mopo.repository.LanguageRepository;
import com.mopo.repository.MovieExternalIdRepository;
import com.mopo.repository.MovieFieldSourceRepository;
import com.mopo.repository.MovieGenreRepository;
import com.mopo.repository.MovieLanguageRepository;
import com.mopo.repository.MoviePersonRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.MovieVersionRepository;
import com.mopo.repository.PersonRepository;
import com.mopo.repository.WikidataMovieLookupRepository;
import com.mopo.repository.WikidataMovieLookupRepository.MovieDedupeRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.transaction.annotation.Transactional;

import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Imports Telugu-original films from Wikidata (CC0) into the context tier
 * of the two-tier catalog.
 *
 * <p>Licensing rules baked in here:
 * <ul>
 *   <li>Only Wikidata (CC0) fields are written. TMDB/IMDb values are stored
 *       as identifiers only — no TMDB metadata ever enters
 *       {@code contextText} (TMDB's free API terms ban AI/ML use), and no
 *       IMDb dataset content is imported (non-commercial license).</li>
 *   <li>Matched display-tier records are never overwritten; the import only
 *       links the QID and fills empty CC0 context fields, recording
 *       per-field provenance in movie_field_source.</li>
 * </ul>
 *
 * <p>Dedupe order: TMDB ID -&gt; Wikidata QID -&gt; IMDb ID -&gt; normalized
 * fuzzy title+year+director (never title alone). Net-new records are
 * classified {@code context_only} when they meet the minimum (title +
 * variant/alias + year + director-or-cast), else {@code hidden}. The
 * import is idempotent by wikidataQid. Matching/classification mirrors
 * scripts/wikidata_telugu_dry_run.py.
 *
 * <p>Analytics-ready notes: per-field lineage rows are written to
 * movie_field_source; contextText is embedding-ready CC0 prose. The V45
 * normalized tables are populated alongside the denormalized movie columns,
 * idempotently (exists-checks mirroring ON CONFLICT DO NOTHING on each
 * table's unique key): movie_external_id (wikidata/tmdb/imdb identifiers
 * only), person + movie_person (director / cast with billing order),
 * genre + movie_genre, language + movie_language (original, te), and
 * movie_version (original, te, release status). This also runs when
 * linking a matched existing record, so re-import backfills any missing
 * normalized rows without overwriting display data.
 */
@Service
public class WikidataCatalogImportService {

    private static final Logger logger = LoggerFactory.getLogger(WikidataCatalogImportService.class);

    public static final String SOURCE = "wikidata";
    public static final String LICENSE = "CC0";
    /** P364 is explicit on Wikidata but community-edited; not a full 1.0. */
    static final double ORIGINAL_LANGUAGE_CONFIDENCE = 0.95;
    static final int CAST_CAP = 10;

    private final MovieRepository movieRepository;
    private final WikidataMovieLookupRepository lookupRepository;
    private final MovieFieldSourceRepository fieldSourceRepository;
    private final MovieExternalIdRepository externalIdRepository;
    private final PersonRepository personRepository;
    private final MoviePersonRepository moviePersonRepository;
    private final GenreRepository genreRepository;
    private final MovieGenreRepository movieGenreRepository;
    private final LanguageRepository languageRepository;
    private final MovieLanguageRepository movieLanguageRepository;
    private final MovieVersionRepository movieVersionRepository;
    private final JdbcTemplate jdbc;
    private final PlatformTransactionManager transactionManager;

    public WikidataCatalogImportService(MovieRepository movieRepository,
                                        WikidataMovieLookupRepository lookupRepository,
                                        MovieFieldSourceRepository fieldSourceRepository,
                                        MovieExternalIdRepository externalIdRepository,
                                        PersonRepository personRepository,
                                        MoviePersonRepository moviePersonRepository,
                                        GenreRepository genreRepository,
                                        MovieGenreRepository movieGenreRepository,
                                        LanguageRepository languageRepository,
                                        MovieLanguageRepository movieLanguageRepository,
                                        MovieVersionRepository movieVersionRepository,
                                        JdbcTemplate jdbc,
                                        PlatformTransactionManager transactionManager) {
        this.movieRepository = movieRepository;
        this.lookupRepository = lookupRepository;
        this.fieldSourceRepository = fieldSourceRepository;
        this.externalIdRepository = externalIdRepository;
        this.personRepository = personRepository;
        this.moviePersonRepository = moviePersonRepository;
        this.genreRepository = genreRepository;
        this.movieGenreRepository = movieGenreRepository;
        this.languageRepository = languageRepository;
        this.movieLanguageRepository = movieLanguageRepository;
        this.movieVersionRepository = movieVersionRepository;
        this.jdbc = jdbc;
        this.transactionManager = transactionManager;
    }

    public enum MatchMethod { TMDB_ID, QID, IMDB_ID, FUZZY_STRONG, FUZZY_MEDIUM, NONE }

    /** Outcome counts for one import (or dry-run) batch. */
    public record ImportResult(
            boolean dryRun,
            int totalFilms,
            int matchedByTmdbId,
            int matchedByQid,
            int matchedByImdbId,
            int matchedFuzzyStrong,
            int matchedFuzzyMedium,
            int createdContextOnly,
            int createdHidden,
            int updatedExisting,
            int skippedNoTitle) {

        public int matchedTotal() {
            return matchedByTmdbId + matchedByQid + matchedByImdbId
                    + matchedFuzzyStrong + matchedFuzzyMedium;
        }
    }

    /**
     * Import (or, with {@code dryRun=true}, only measure) a batch of
     * Wikidata films. Dry-run performs no writes.
     */
    @Transactional
    public ImportResult importFilms(List<WikidataFilm> films, boolean dryRun) {
        CatalogIndex index = CatalogIndex.of(lookupRepository.findAllDedupeRows());

        int byTmdb = 0, byQid = 0, byImdb = 0, fuzzyStrong = 0, fuzzyMedium = 0;
        int createdContext = 0, createdHidden = 0, updated = 0, skipped = 0;

        for (WikidataFilm film : films) {
            Match match = index.match(film);
            switch (match.method()) {
                case TMDB_ID -> byTmdb++;
                case QID -> byQid++;
                case IMDB_ID -> byImdb++;
                case FUZZY_STRONG -> fuzzyStrong++;
                case FUZZY_MEDIUM -> fuzzyMedium++;
                case NONE -> { /* net-new, handled below */ }
            }

            if (match.method() != MatchMethod.NONE) {
                if (!dryRun && linkExisting(film, match.movieId())) {
                    updated++;
                } else if (dryRun) {
                    updated++; // would link/fill
                }
                continue;
            }

            if (film.bestTitle() == null) {
                skipped++; // cannot create a nameless record
                continue;
            }
            String tier = classify(film);
            if (Movie.TIER_CONTEXT_ONLY.equals(tier)) {
                createdContext++;
            } else {
                createdHidden++;
            }
            if (!dryRun) {
                Movie created = movieRepository.save(toMovie(film, tier));
                recordFieldSources(created.getId(), film);
                populateNormalized(created, film);
                index.add(created); // later films in the batch dedupe against it
            }
        }

        ImportResult result = new ImportResult(dryRun, films.size(), byTmdb, byQid,
                byImdb, fuzzyStrong, fuzzyMedium, createdContext, createdHidden,
                updated, skipped);
        logger.info("Wikidata import {}: {}", dryRun ? "(dry-run)" : "", result);
        return result;
    }

    /**
     * Link a matched existing record to its Wikidata item: set the QID if
     * absent and fill empty CC0 context fields. Never overwrites existing
     * (e.g. TMDB-sourced display) data, never changes the tier.
     *
     * @return true if anything was changed
     */
    private boolean linkExisting(WikidataFilm film, Long movieId) {
        Movie movie = movieRepository.findById(movieId).orElse(null);
        if (movie == null) {
            return false;
        }
        boolean changed = false;
        if (movie.getWikidataQid() == null && film.qid() != null) {
            movie.setWikidataQid(film.qid());
            changed = true;
        }
        if (isBlank(movie.getContextText())) {
            movie.setContextText(buildContextText(film));
            changed = true;
        }
        if (isBlank(movie.getTitleAliases()) && film.hasVariant()) {
            movie.setTitleAliases(aliasesText(film));
            changed = true;
        }
        if (movie.getOriginalLanguageConfidence() == null
                && "te".equals(movie.getOriginalLanguage())) {
            movie.setOriginalLanguageConfidence(ORIGINAL_LANGUAGE_CONFIDENCE);
            changed = true;
        }
        if (changed) {
            movieRepository.save(movie);
        }
        // Always (idempotently) backfill lineage + normalized rows for a
        // matched record, even when the movie row itself needed no change
        // (e.g. first re-import after V45 landed).
        recordFieldSources(movie.getId(), film);
        boolean normalizedAdded = populateNormalized(movie, film);
        return changed || normalizedAdded;
    }

    /** Build a new context_only/hidden Movie purely from CC0 fields. */
    static Movie toMovie(WikidataFilm film, String tier) {
        Movie movie = new Movie();
        movie.setTitle(film.bestTitle());
        movie.setTitleAliases(film.hasVariant() ? aliasesText(film) : null);
        movie.setDirector(film.directors().isEmpty() ? null
                : String.join(", ", film.directors()));
        movie.setCast(film.cast().isEmpty() ? null
                : String.join(", ", film.cast().stream().limit(CAST_CAP).toList()));
        movie.setGenre(film.genres().isEmpty() ? null
                : String.join(", ", film.genres()));
        movie.setLanguage("Telugu");
        movie.setOriginalLanguage("te");
        movie.setOriginalLanguageConfidence(ORIGINAL_LANGUAGE_CONFIDENCE);
        movie.setReleaseDate(parseReleaseDate(film));
        movie.setReleaseStatus(releaseStatus(film));
        // Identifiers only — no TMDB/IMDb metadata is imported.
        movie.setTmdbId(film.tmdbId());
        movie.setImdbId(film.imdbId());
        movie.setVisibilityTier(tier);
        movie.setCatalogSource(SOURCE);
        movie.setCatalogLicense(LICENSE);
        movie.setWikidataQid(film.qid());
        movie.setContextText(buildContextText(film));
        movie.setQualityScore(qualityScore(film));
        movie.setConfidenceScore(confidenceScore(film));
        // description/posterUrl stay null: Wikidata has no CC0 synopsis or
        // poster for these, and TMDB text must not be copied in.
        return movie;
    }

    /**
     * Populate the V45 normalized tables for one film, idempotently:
     * every insert is guarded by an exists-check on the table's unique
     * key (ON CONFLICT DO NOTHING semantics), so re-import is a no-op.
     * External IDs are identifiers only. Never overwrites existing rows
     * (e.g. V45-backfilled 'actor' rows or another movie's external ID).
     *
     * @return true if any row was inserted
     */
    private boolean populateNormalized(Movie movie, WikidataFilm film) {
        Long movieId = movie.getId();
        boolean added = false;

        // movie_external_id: wikidata QID, tmdb, imdb (identifier only).
        added |= addExternalId(movieId, SOURCE, film.qid());
        added |= addExternalId(movieId, "tmdb",
                film.tmdbId() == null ? null : String.valueOf(film.tmdbId()));
        added |= addExternalId(movieId, "imdb", film.imdbId());

        // person + movie_person: directors, then cast with billing order.
        added |= addPeople(movieId, film.directors(), "director", false);
        added |= addPeople(movieId, film.cast(), "actor", true);

        // genre + movie_genre (case-insensitive reuse of existing genres).
        Set<String> seenGenres = new HashSet<>();
        for (String raw : film.genres()) {
            if (isBlank(raw) || !seenGenres.add(raw.trim().toLowerCase())) {
                continue;
            }
            String name = truncate(raw.trim(), 100);
            Genre genre = genreRepository.findFirstByNameIgnoreCase(name)
                    .orElseGet(() -> genreRepository.save(new Genre(name)));
            if (!movieGenreRepository.existsByMovieIdAndGenreId(movieId, genre.getId())) {
                MovieGenre link = new MovieGenre(movieId, genre.getId());
                link.setSource(SOURCE);
                movieGenreRepository.save(link);
                added = true;
            }
        }

        // language + movie_language: original language is Telugu (P364).
        if (!languageRepository.existsById("te")) {
            languageRepository.save(new Language("te", "Telugu"));
            added = true;
        }
        if (!movieLanguageRepository
                .existsByMovieIdAndLanguageCodeAndRole(movieId, "te", "original")) {
            MovieLanguage link = new MovieLanguage(movieId, "te", "original");
            link.setPrimary(true);
            link.setSource(SOURCE);
            movieLanguageRepository.save(link);
            added = true;
        }

        // movie_version: the original Telugu version.
        if (!movieVersionRepository
                .existsByMovieIdAndVersionTypeAndLanguageCode(movieId, "original", "te")) {
            String status = releaseStatus(film);
            movieVersionRepository.save(new MovieVersion(movieId, "original", "te",
                    status != null ? status : movie.getReleaseStatus(),
                    movie.getReleaseDate() != null
                            ? movie.getReleaseDate() : parseReleaseDate(film),
                    truncate(movie.getTitle() != null ? movie.getTitle() : film.bestTitle(), 500),
                    SOURCE));
            added = true;
        }
        return added;
    }

    private boolean addExternalId(Long movieId, String source, String externalId) {
        if (isBlank(externalId)) {
            return false;
        }
        String id = truncate(externalId.trim(), 255);
        // UNIQUE(source, external_id) is global: if another movie already
        // owns this identifier, do nothing rather than steal/reassign it.
        if (externalIdRepository.existsBySourceAndExternalId(source, id)) {
            return false;
        }
        externalIdRepository.save(new MovieExternalId(movieId, source, id));
        return true;
    }

    private boolean addPeople(Long movieId, List<String> names, String role,
                              boolean withBillingOrder) {
        boolean added = false;
        Set<String> seen = new HashSet<>();
        int billing = 0;
        for (String raw : names) {
            if (withBillingOrder && billing >= CAST_CAP) {
                break;
            }
            if (isBlank(raw)) {
                continue;
            }
            billing++;
            String name = truncate(raw.trim(), 255);
            String normalized = name.toLowerCase().replaceAll("\\s+", " ");
            if (!seen.add(normalized)) {
                continue; // duplicate credit in the same film/role
            }
            // normalized_name matches the V45 backfill key (LOWER(TRIM(name)))
            // so Wikidata people reuse backfilled person rows.
            Person person = personRepository
                    .findFirstByNormalizedNameOrderByIdAsc(normalized)
                    .orElseGet(() -> personRepository.save(new Person(name, normalized)));
            if (!moviePersonRepository
                    .existsByMovieIdAndPersonIdAndRole(movieId, person.getId(), role)) {
                MoviePerson link = new MoviePerson(movieId, person.getId(), role);
                if (withBillingOrder) {
                    link.setBillingOrder(billing);
                }
                link.setSource(SOURCE);
                moviePersonRepository.save(link);
                added = true;
            }
        }
        return added;
    }

    private static String truncate(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }

    private void recordFieldSources(Long movieId, WikidataFilm film) {
        Map<String, Boolean> present = new LinkedHashMap<>();
        present.put("title", film.bestTitle() != null);
        present.put("titleAliases", film.hasVariant());
        present.put("director", !film.directors().isEmpty());
        present.put("cast", !film.cast().isEmpty());
        present.put("genre", !film.genres().isEmpty());
        present.put("releaseDate", film.year() != null);
        present.put("contextText", true);
        present.put("originalLanguage", true);
        present.forEach((field, isPresent) -> {
            if (isPresent && !fieldSourceRepository
                    .existsByMovieIdAndFieldNameAndSource(movieId, field, SOURCE)) {
                fieldSourceRepository.save(
                        new MovieFieldSource(movieId, field, SOURCE, LICENSE, film.qid()));
            }
        });
    }

    // ---- Classification & scoring (pure; mirrored in the dry-run script) ----

    /** context_only minimum: title + variant/alias + year + director-or-cast. */
    public static String classify(WikidataFilm film) {
        boolean minimum = film.title() != null && !film.title().isBlank()
                && film.hasVariant()
                && film.year() != null
                && film.hasPeople();
        return minimum ? Movie.TIER_CONTEXT_ONLY : Movie.TIER_HIDDEN;
    }

    /** 0..1 field-completeness richness of the CC0 record. */
    public static double qualityScore(WikidataFilm film) {
        double score = 0.0;
        if (film.title() != null && !film.title().isBlank()) score += 0.20;
        if (film.hasVariant()) score += 0.15;
        if (film.year() != null) score += 0.20;
        if (!film.directors().isEmpty()) score += 0.15;
        if (!film.cast().isEmpty()) score += 0.15;
        if (!film.genres().isEmpty()) score += 0.10;
        if (film.tmdbId() != null || film.imdbId() != null) score += 0.05;
        return Math.min(1.0, score);
    }

    /** 0..1 confidence this is a real, correctly-identified Telugu film. */
    public static double confidenceScore(WikidataFilm film) {
        double score = 0.50; // explicit P364=Telugu + film type on Wikidata
        if (film.year() != null) score += 0.15;
        if (film.hasPeople()) score += 0.15;
        if (film.hasVariant()) score += 0.10;
        if (film.tmdbId() != null || film.imdbId() != null) score += 0.10;
        return Math.min(1.0, score);
    }

    /**
     * Embedding/grounding-ready prose built ONLY from CC0 Wikidata fields.
     * Never add TMDB overview text here.
     */
    public static String buildContextText(WikidataFilm film) {
        StringBuilder sb = new StringBuilder();
        String title = film.bestTitle();
        if (title != null) {
            sb.append(title);
            if (film.year() != null) {
                sb.append(" (").append(film.year()).append(")");
            }
            sb.append(". ");
        }
        sb.append("Telugu-language film");
        if (!film.genres().isEmpty()) {
            sb.append(" (").append(String.join(", ", film.genres())).append(")");
        }
        sb.append(". ");
        if (film.teluguTitle() != null && !film.teluguTitle().isBlank()
                && !film.teluguTitle().equals(title)) {
            sb.append("Telugu title: ").append(film.teluguTitle()).append(". ");
        }
        if (!film.aliases().isEmpty()) {
            sb.append("Also known as: ")
                    .append(String.join("; ", film.aliases())).append(". ");
        }
        if (!film.directors().isEmpty()) {
            sb.append("Directed by ")
                    .append(String.join(", ", film.directors())).append(". ");
        }
        if (!film.cast().isEmpty()) {
            sb.append("Cast: ").append(String.join(", ",
                    film.cast().stream().limit(CAST_CAP).toList())).append(". ");
        }
        if (film.qid() != null) {
            sb.append("Wikidata: ").append(film.qid()).append(".");
        }
        return sb.toString().trim();
    }

    static String aliasesText(WikidataFilm film) {
        List<String> aliases = new ArrayList<>();
        if (film.teluguTitle() != null && !film.teluguTitle().isBlank()
                && !film.teluguTitle().equals(film.title())) {
            aliases.add(film.teluguTitle());
        }
        aliases.addAll(film.aliases());
        return aliases.isEmpty() ? null : String.join("\n", aliases);
    }

    static LocalDate parseReleaseDate(WikidataFilm film) {
        if (film.releaseDate() != null) {
            try {
                // Wikidata dates can be year-precision ("1975-01-01T00:00:00Z"
                // with precision 9); the date part is still parseable.
                return LocalDate.parse(film.releaseDate().substring(0, 10));
            } catch (RuntimeException ignored) {
                // fall through to year-only
            }
        }
        return film.year() != null ? LocalDate.of(film.year(), 1, 1) : null;
    }

    static String releaseStatus(WikidataFilm film) {
        if (film.year() == null) {
            return null;
        }
        return film.year() <= LocalDate.now().getYear() ? "released" : "announced";
    }

    // ---- Normalization & fuzzy matching (mirrors the dry-run script) ----

    private static final String[][] DIGRAPHS = {
            {"aa", "a"}, {"ee", "i"}, {"ii", "i"}, {"oo", "u"}, {"uu", "u"},
            {"th", "t"}, {"dh", "d"}, {"bh", "b"}, {"gh", "g"}, {"kh", "k"},
            {"ph", "f"}, {"zh", "z"}, {"sh", "s"}, {"ch", "c"},
    };

    /** Lowercase, strip accents/punctuation, fold transliteration digraphs. */
    public static String normalize(String text) {
        if (text == null) {
            return "";
        }
        String stripped = Normalizer.normalize(text, Normalizer.Form.NFKD)
                .replaceAll("\\p{M}", "")
                .toLowerCase()
                .replaceAll("[^a-z0-9 ]+", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (stripped.startsWith("the ")) {
            stripped = stripped.substring(4);
        }
        for (String[] pair : DIGRAPHS) {
            stripped = stripped.replace(pair[0], pair[1]);
        }
        return stripped.replace("w", "v").replaceAll("\\s+", " ").trim();
    }

    /** Normalized full name plus surname+initial fallback keys. */
    static Set<String> personKeys(String name) {
        String norm = normalize(name);
        if (norm.isEmpty()) {
            return Set.of();
        }
        Set<String> keys = new HashSet<>();
        keys.add(norm);
        String[] parts = norm.split(" ");
        if (parts.length >= 2) {
            keys.add(parts[parts.length - 1] + " " + parts[0].charAt(0));
            keys.add(parts[0] + " " + parts[parts.length - 1].charAt(0));
        }
        return keys;
    }

    /**
     * @return TRUE/FALSE when both sides name a director, null when the
     *         director is unknown on either side.
     */
    static Boolean directorsOverlap(List<String> wikidataDirectors, String catalogDirector) {
        if (wikidataDirectors.isEmpty() || isBlank(catalogDirector)) {
            return null;
        }
        Set<String> wikiKeys = wikidataDirectors.stream()
                .flatMap(d -> personKeys(d).stream()).collect(Collectors.toSet());
        for (String name : catalogDirector.split("[,/&]")) {
            if (personKeys(name.trim()).stream().anyMatch(wikiKeys::contains)) {
                return Boolean.TRUE;
            }
        }
        return Boolean.FALSE;
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }

    record Match(MatchMethod method, Long movieId) {
        static final Match NONE = new Match(MatchMethod.NONE, null);
    }

    /** In-memory dedupe index over the existing catalog. */
    static final class CatalogIndex {
        private final Map<Integer, Long> byTmdbId = new HashMap<>();
        private final Map<String, Long> byQid = new HashMap<>();
        private final Map<String, Long> byImdbId = new HashMap<>();
        private final Map<String, List<MovieDedupeRow>> byTitle = new HashMap<>();

        static CatalogIndex of(List<MovieDedupeRow> rows) {
            CatalogIndex index = new CatalogIndex();
            rows.forEach(index::addRow);
            return index;
        }

        void add(Movie movie) {
            addRow(new SimpleRow(movie.getId(), movie.getTitle(), movie.getReleaseDate(),
                    movie.getDirector(), movie.getTmdbId(), movie.getImdbId(),
                    movie.getWikidataQid(), movie.getVisibilityTier()));
        }

        private void addRow(MovieDedupeRow row) {
            if (row.getTmdbId() != null) byTmdbId.putIfAbsent(row.getTmdbId(), row.getId());
            if (row.getWikidataQid() != null) byQid.putIfAbsent(row.getWikidataQid(), row.getId());
            if (row.getImdbId() != null) byImdbId.putIfAbsent(row.getImdbId(), row.getId());
            String key = normalize(row.getTitle());
            if (!key.isEmpty()) {
                byTitle.computeIfAbsent(key, k -> new ArrayList<>()).add(row);
            }
        }

        Match match(WikidataFilm film) {
            if (film.tmdbId() != null && byTmdbId.containsKey(film.tmdbId())) {
                return new Match(MatchMethod.TMDB_ID, byTmdbId.get(film.tmdbId()));
            }
            if (film.qid() != null && byQid.containsKey(film.qid())) {
                return new Match(MatchMethod.QID, byQid.get(film.qid()));
            }
            if (film.imdbId() != null && byImdbId.containsKey(film.imdbId())) {
                return new Match(MatchMethod.IMDB_ID, byImdbId.get(film.imdbId()));
            }
            Set<String> titleKeys = new HashSet<>();
            titleKeys.add(normalize(film.title()));
            film.aliases().forEach(a -> titleKeys.add(normalize(a)));
            titleKeys.remove("");

            Match medium = null;
            Set<Long> seen = new HashSet<>();
            for (String key : titleKeys) {
                for (MovieDedupeRow row : byTitle.getOrDefault(key, List.of())) {
                    if (!seen.add(row.getId())) {
                        continue;
                    }
                    boolean yearMatch = film.year() != null && row.getReleaseDate() != null
                            && film.year() == row.getReleaseDate().getYear();
                    if (!yearMatch) {
                        continue; // never match on title alone
                    }
                    Boolean directorMatch = directorsOverlap(film.directors(), row.getDirector());
                    if (Boolean.TRUE.equals(directorMatch)) {
                        return new Match(MatchMethod.FUZZY_STRONG, row.getId());
                    }
                    if (directorMatch == null && medium == null) {
                        medium = new Match(MatchMethod.FUZZY_MEDIUM, row.getId());
                    }
                    // director mismatch = likely a remake; do not match
                }
            }
            return medium != null ? medium : Match.NONE;
        }
    }


    // ---- Bulk write path (job) ----
    //
    // Why: live Dec 12, 2026 the per-film JPA path ran ~50 films/10 min
    // (~12s/film, ~24h for 7,311). Each film cost 40-60 DB round trips
    // (exists-checks + saves for field sources, external IDs, people,
    // genres, language, version) across the Oregon backend -> Singapore
    // DB link, and IDENTITY keys disable Hibernate insert batching, so
    // saveAll would not have helped. This path preloads all dedupe /
    // existence state ONCE per job run into in-memory maps, then writes
    // each 500-film batch with a handful of multi-row JDBC inserts
    // (RETURNING id) and multi-row child inserts: ~15 round trips per
    // batch instead of ~25,000. Semantics (matching tiers,
    // classification, counts, idempotency) mirror importFilms exactly;
    // dry-run stays on the synchronous path above.

    static final int BULK_BATCH_SIZE = 500;

    @FunctionalInterface
    public interface ProgressListener {
        void onProgress(int processedFilms, ImportResult cumulative);
    }

    /** Mutable per-movie link state, preloaded once per bulk run. */
    private static final class LinkState {
        String qid;
        boolean contextBlank;
        boolean aliasesBlank;
        String originalLanguage;
        Double confidence;
        String releaseStatus;
        LocalDate releaseDate;
        String title;
        // Pending update values (null = leave column as-is).
        String newQid, newContext, newAliases;
        Double newConfidence;
        boolean dirty;
    }

    private static final class BulkSession {
        CatalogIndex index;
        final Map<Long, LinkState> linkStates = new HashMap<>();
        final Set<String> externalIds = new HashSet<>();      // source|id
        final Set<String> fieldSources = new HashSet<>();     // movieId|field
        final Map<String, Long> personByNormalized = new HashMap<>();
        final Map<String, Long> genreByLowerName = new HashMap<>();
        final Set<String> moviePersonKeys = new HashSet<>();  // m|p|role
        final Set<String> movieGenreKeys = new HashSet<>();   // m|g
        final Set<String> movieLanguageKeys = new HashSet<>();// m|te|original
        final Set<String> movieVersionKeys = new HashSet<>(); // m|original|te
        boolean languageTeExists;
    }

    private record Work(WikidataFilm film, long movieId, boolean create) { }

    /**
     * Write-import the full payload with preloaded caches and batched
     * JDBC writes. Each batch commits in its own transaction; progress
     * is reported after every batch. Idempotent like {@link #importFilms}.
     */
    public ImportResult importFilmsBulk(List<WikidataFilm> films,
                                        ProgressListener progress) {
        BulkSession session = preloadBulkSession();
        int byTmdb = 0, byQid = 0, byImdb = 0, fuzzyStrong = 0, fuzzyMedium = 0;
        int createdContext = 0, createdHidden = 0, updated = 0, skipped = 0;
        long nextTempId = -1;

        for (int from = 0; from < films.size(); from += BULK_BATCH_SIZE) {
            long batchStartNanos = System.nanoTime();
            List<WikidataFilm> batch = films.subList(
                    from, Math.min(films.size(), from + BULK_BATCH_SIZE));
            List<Work> works = new ArrayList<>();
            Map<Long, Movie> pendingCreates = new LinkedHashMap<>();

            for (WikidataFilm film : batch) {
                Match match = session.index.match(film);
                switch (match.method()) {
                    case TMDB_ID -> byTmdb++;
                    case QID -> byQid++;
                    case IMDB_ID -> byImdb++;
                    case FUZZY_STRONG -> fuzzyStrong++;
                    case FUZZY_MEDIUM -> fuzzyMedium++;
                    case NONE -> { }
                }
                if (match.method() != MatchMethod.NONE) {
                    works.add(new Work(film, match.movieId(), false));
                    continue;
                }
                if (film.bestTitle() == null) {
                    skipped++;
                    continue;
                }
                String tier = classify(film);
                if (Movie.TIER_CONTEXT_ONLY.equals(tier)) {
                    createdContext++;
                } else {
                    createdHidden++;
                }
                Movie movie = toMovie(film, tier);
                long tempId = nextTempId--;
                movie.setId(tempId);
                pendingCreates.put(tempId, movie);
                session.index.add(movie);
                session.linkStates.put(tempId, linkStateOf(movie));
                works.add(new Work(film, tempId, true));
            }

            int batchUpdated = new TransactionTemplate(transactionManager)
                    .execute(status -> writeBatch(session, works, pendingCreates));
            updated += batchUpdated;

            int processed = from + batch.size();
            ImportResult cumulative = new ImportResult(false, processed, byTmdb,
                    byQid, byImdb, fuzzyStrong, fuzzyMedium, createdContext,
                    createdHidden, updated, skipped);
            if (progress != null) {
                progress.onProgress(processed, cumulative);
            }
            logger.info("Wikidata bulk import progress {}/{}: {} (batch {} films in {} ms)",
                    processed, films.size(), cumulative, batch.size(),
                    (System.nanoTime() - batchStartNanos) / 1_000_000);
        }

        ImportResult result = new ImportResult(false, films.size(), byTmdb, byQid,
                byImdb, fuzzyStrong, fuzzyMedium, createdContext, createdHidden,
                updated, skipped);
        logger.info("Wikidata bulk import complete: {}", result);
        return result;
    }

    private static LinkState linkStateOf(Movie movie) {
        LinkState s = new LinkState();
        s.qid = movie.getWikidataQid();
        s.contextBlank = isBlank(movie.getContextText());
        s.aliasesBlank = isBlank(movie.getTitleAliases());
        s.originalLanguage = movie.getOriginalLanguage();
        s.confidence = movie.getOriginalLanguageConfidence();
        s.releaseStatus = movie.getReleaseStatus();
        s.releaseDate = movie.getReleaseDate();
        s.title = movie.getTitle();
        return s;
    }

    /** One bulk preload: ~10 queries total, regardless of payload size. */
    private BulkSession preloadBulkSession() {
        BulkSession s = new BulkSession();
        s.index = CatalogIndex.of(lookupRepository.findAllDedupeRows());
        jdbc.query("SELECT id, wikidata_qid, context_text, title_aliases, "
                + "original_language, original_language_confidence, "
                + "release_status, release_date, title FROM movie", rs -> {
            LinkState state = new LinkState();
            state.qid = rs.getString(2);
            state.contextBlank = isBlank(rs.getString(3));
            state.aliasesBlank = isBlank(rs.getString(4));
            state.originalLanguage = rs.getString(5);
            double conf = rs.getDouble(6);
            state.confidence = rs.wasNull() ? null : conf;
            state.releaseStatus = rs.getString(7);
            java.sql.Date date = rs.getDate(8);
            state.releaseDate = date == null ? null : date.toLocalDate();
            state.title = rs.getString(9);
            s.linkStates.put(rs.getLong(1), state);
        });
        jdbc.query("SELECT source, external_id FROM movie_external_id",
                rs -> { s.externalIds.add(rs.getString(1) + "|" + rs.getString(2)); });
        jdbc.query("SELECT movie_id, field_name FROM movie_field_source "
                        + "WHERE source = '" + SOURCE + "'",
                rs -> { s.fieldSources.add(rs.getLong(1) + "|" + rs.getString(2)); });
        // First (lowest id) person wins per normalized name, mirroring
        // findFirstByNormalizedNameOrderByIdAsc.
        jdbc.query("SELECT id, normalized_name FROM person ORDER BY id",
                rs -> { s.personByNormalized.putIfAbsent(rs.getString(2), rs.getLong(1)); });
        jdbc.query("SELECT id, name FROM genre",
                rs -> { s.genreByLowerName.putIfAbsent(
                        rs.getString(2).toLowerCase(), rs.getLong(1)); });
        jdbc.query("SELECT movie_id, person_id, role FROM movie_person",
                rs -> { s.moviePersonKeys.add(
                        rs.getLong(1) + "|" + rs.getLong(2) + "|" + rs.getString(3)); });
        jdbc.query("SELECT movie_id, genre_id FROM movie_genre",
                rs -> { s.movieGenreKeys.add(rs.getLong(1) + "|" + rs.getLong(2)); });
        jdbc.query("SELECT movie_id FROM movie_language "
                        + "WHERE language_code = 'te' AND role = 'original'",
                rs -> { s.movieLanguageKeys.add(rs.getLong(1) + "|te|original"); });
        jdbc.query("SELECT movie_id FROM movie_version "
                        + "WHERE version_type = 'original' AND language_code = 'te'",
                rs -> { s.movieVersionKeys.add(rs.getLong(1) + "|original|te"); });
        s.languageTeExists = !jdbc.queryForList(
                "SELECT code FROM language WHERE code = 'te'").isEmpty();
        return s;
    }

    /**
     * Write one batch inside the caller's transaction.
     *
     * @return number of matched-existing films changed (updatedExisting)
     */
    private int writeBatch(BulkSession s, List<Work> works,
                           Map<Long, Movie> pendingCreates) {
        // 1) Create missing people/genres for the whole batch first, so
        //    child-row planning below has real IDs.
        ensurePeople(s, works);
        ensureGenres(s, works);
        // 2) Insert new movies, remap temp IDs to real IDs everywhere.
        Map<Long, Long> realIds = insertMovies(pendingCreates);
        for (Map.Entry<Long, Long> e : realIds.entrySet()) {
            LinkState state = s.linkStates.remove(e.getKey());
            if (state != null) {
                s.linkStates.put(e.getValue(), state);
            }
            pendingCreates.get(e.getKey()).setId(e.getValue());
        }

        // 3) Plan child rows + link updates in original film order,
        //    consulting/updating the in-memory existence caches.
        List<Object[]> fieldSourceRows = new ArrayList<>();
        List<Object[]> externalIdRows = new ArrayList<>();
        List<Object[]> moviePersonRows = new ArrayList<>();
        List<Object[]> movieGenreRows = new ArrayList<>();
        List<Object[]> movieLanguageRows = new ArrayList<>();
        List<Object[]> movieVersionRows = new ArrayList<>();
        boolean insertLanguageTe = false;
        int updated = 0;

        for (Work work : works) {
            WikidataFilm film = work.film();
            long movieId = realIds.getOrDefault(work.movieId(), work.movieId());
            LinkState state = s.linkStates.get(movieId);
            boolean changed = false;
            if (!work.create()) {
                if (state == null) {
                    continue; // matched row vanished; mirror linkExisting
                }
                if (state.qid == null && film.qid() != null) {
                    state.qid = film.qid();
                    state.newQid = film.qid();
                    changed = true;
                }
                if (state.contextBlank) {
                    state.newContext = buildContextText(film);
                    state.contextBlank = false;
                    changed = true;
                }
                if (state.aliasesBlank && film.hasVariant()) {
                    state.newAliases = aliasesText(film);
                    state.aliasesBlank = false;
                    changed = true;
                }
                if (state.confidence == null
                        && "te".equals(state.originalLanguage)) {
                    state.confidence = ORIGINAL_LANGUAGE_CONFIDENCE;
                    state.newConfidence = ORIGINAL_LANGUAGE_CONFIDENCE;
                    changed = true;
                }
                if (changed) {
                    state.dirty = true;
                }
            }
            boolean added = planFieldSources(s, movieId, film, fieldSourceRows);
            added |= planExternalId(s, movieId, SOURCE, film.qid(), externalIdRows);
            added |= planExternalId(s, movieId, "tmdb",
                    film.tmdbId() == null ? null : String.valueOf(film.tmdbId()),
                    externalIdRows);
            added |= planExternalId(s, movieId, "imdb", film.imdbId(), externalIdRows);
            added |= planPeople(s, movieId, film.directors(), "director", false,
                    moviePersonRows);
            added |= planPeople(s, movieId, film.cast(), "actor", true,
                    moviePersonRows);
            added |= planGenres(s, movieId, film, movieGenreRows);
            if (!s.languageTeExists) {
                s.languageTeExists = true;
                insertLanguageTe = true;
                added = true;
            }
            if (s.movieLanguageKeys.add(movieId + "|te|original")) {
                movieLanguageRows.add(new Object[]{movieId, "te", "original",
                        true, SOURCE});
                added = true;
            }
            if (s.movieVersionKeys.add(movieId + "|original|te")) {
                String status = releaseStatus(film);
                movieVersionRows.add(new Object[]{movieId, "original", "te",
                        status != null ? status
                                : (state == null ? null : state.releaseStatus),
                        sqlDate(state != null && state.releaseDate != null
                                ? state.releaseDate : parseReleaseDate(film)),
                        truncate(state != null && state.title != null
                                ? state.title : film.bestTitle(), 500),
                        SOURCE});
                added = true;
            }
            if (!work.create() && (changed || added)) {
                updated++;
            }
        }

        // 4) Flush: one multi-row insert per table + link updates.
        if (insertLanguageTe) {
            jdbc.update("INSERT INTO language (code, name) VALUES ('te', 'Telugu') "
                    + "ON CONFLICT (code) DO NOTHING");
        }
        multiRowInsert("INSERT INTO movie_field_source "
                + "(movie_id, field_name, source, license, source_id)",
                fieldSourceRows,
                " ON CONFLICT (movie_id, field_name, source) DO NOTHING");
        multiRowInsert("INSERT INTO movie_external_id (movie_id, source, external_id)",
                externalIdRows,
                " ON CONFLICT (source, external_id) DO NOTHING");
        multiRowInsert("INSERT INTO movie_person "
                + "(movie_id, person_id, role, billing_order, source)",
                moviePersonRows,
                " ON CONFLICT (movie_id, person_id, role) DO NOTHING");
        multiRowInsert("INSERT INTO movie_genre (movie_id, genre_id, source)",
                movieGenreRows,
                " ON CONFLICT (movie_id, genre_id) DO NOTHING");
        multiRowInsert("INSERT INTO movie_language "
                + "(movie_id, language_code, role, is_primary, source)",
                movieLanguageRows,
                " ON CONFLICT (movie_id, language_code, role) DO NOTHING");
        multiRowInsert("INSERT INTO movie_version "
                + "(movie_id, version_type, language_code, release_status, "
                + "release_date, title, source)",
                movieVersionRows,
                " ON CONFLICT (movie_id, version_type, language_code) DO NOTHING");

        List<Object[]> linkUpdates = new ArrayList<>();
        for (Map.Entry<Long, LinkState> e : s.linkStates.entrySet()) {
            LinkState state = e.getValue();
            if (state.dirty) {
                linkUpdates.add(new Object[]{e.getKey(), state.newQid,
                        state.newContext, state.newAliases, state.newConfidence});
                state.dirty = false;
                state.newQid = state.newContext = state.newAliases = null;
                state.newConfidence = null;
            }
        }
        multiRowLinkUpdate(linkUpdates);
        return updated;
    }

    /**
     * Multi-row VALUES insert, chunked under Postgres' 65,535-parameter
     * limit. Why not JdbcTemplate.batchUpdate: without
     * reWriteBatchedInserts, pgjdbc executes a batch as one statement
     * execution per row, and ON CONFLICT DO NOTHING inserts are not
     * rewritten even with it — live Dec 12, 2026 child-row batches
     * degraded past 10 min per 500 films over the Oregon -> Singapore
     * link. One multi-row statement per chunk is one round trip.
     */
    private void multiRowInsert(String insertPrefix, List<Object[]> rows,
                                String suffix) {
        if (rows.isEmpty()) {
            return;
        }
        long startNanos = System.nanoTime();
        int cols = rows.get(0).length;
        int chunkRows = Math.max(1, 20_000 / cols);
        String tuple = "(" + String.join(",",
                java.util.Collections.nCopies(cols, "?")) + ")";
        for (int from = 0; from < rows.size(); from += chunkRows) {
            List<Object[]> chunk = rows.subList(
                    from, Math.min(rows.size(), from + chunkRows));
            StringBuilder sql = new StringBuilder(insertPrefix).append(" VALUES ");
            List<Object> args = new ArrayList<>(chunk.size() * cols);
            for (int i = 0; i < chunk.size(); i++) {
                sql.append(i == 0 ? tuple : "," + tuple);
                args.addAll(java.util.Arrays.asList(chunk.get(i)));
            }
            jdbc.update(sql.append(suffix).toString(), args.toArray());
        }
        logger.info("Wikidata bulk insert {}: {} rows in {} ms",
                insertPrefix, rows.size(),
                (System.nanoTime() - startNanos) / 1_000_000);
    }

    /** Link-existing movie updates as one UPDATE ... FROM (VALUES ...). */
    private void multiRowLinkUpdate(List<Object[]> rows) {
        if (rows.isEmpty()) {
            return;
        }
        long startNanos = System.nanoTime();
        int chunkRows = 20_000 / 5;
        for (int from = 0; from < rows.size(); from += chunkRows) {
            List<Object[]> chunk = rows.subList(
                    from, Math.min(rows.size(), from + chunkRows));
            StringBuilder sql = new StringBuilder(
                    "UPDATE movie m SET "
                    + "wikidata_qid = CASE WHEN v.qid IS NOT NULL "
                    + "THEN CAST(v.qid AS varchar) ELSE m.wikidata_qid END, "
                    + "context_text = CASE WHEN v.ctx IS NOT NULL "
                    + "THEN CAST(v.ctx AS text) ELSE m.context_text END, "
                    + "title_aliases = CASE WHEN v.aliases IS NOT NULL "
                    + "THEN CAST(v.aliases AS text) ELSE m.title_aliases END, "
                    + "original_language_confidence = CASE WHEN v.conf IS NOT NULL "
                    + "THEN CAST(v.conf AS double precision) "
                    + "ELSE m.original_language_confidence END "
                    + "FROM (VALUES ");
            List<Object> args = new ArrayList<>(chunk.size() * 5);
            for (int i = 0; i < chunk.size(); i++) {
                sql.append(i == 0 ? "(?,?,?,?,?)" : ",(?,?,?,?,?)");
                args.addAll(java.util.Arrays.asList(chunk.get(i)));
            }
            sql.append(") AS v(id, qid, ctx, aliases, conf) "
                    + "WHERE m.id = CAST(v.id AS bigint)");
            jdbc.update(sql.toString(), args.toArray());
        }
        logger.info("Wikidata bulk link update: {} rows in {} ms",
                rows.size(), (System.nanoTime() - startNanos) / 1_000_000);
    }

    private static java.sql.Date sqlDate(LocalDate date) {
        return date == null ? null : java.sql.Date.valueOf(date);
    }

    private boolean planFieldSources(BulkSession s, long movieId, WikidataFilm film,
                                     List<Object[]> rows) {
        Map<String, Boolean> present = new LinkedHashMap<>();
        present.put("title", film.bestTitle() != null);
        present.put("titleAliases", film.hasVariant());
        present.put("director", !film.directors().isEmpty());
        present.put("cast", !film.cast().isEmpty());
        present.put("genre", !film.genres().isEmpty());
        present.put("releaseDate", film.year() != null);
        present.put("contextText", true);
        present.put("originalLanguage", true);
        boolean added = false;
        for (Map.Entry<String, Boolean> e : present.entrySet()) {
            if (e.getValue() && s.fieldSources.add(movieId + "|" + e.getKey())) {
                rows.add(new Object[]{movieId, e.getKey(), SOURCE, LICENSE, film.qid()});
                added = true;
            }
        }
        return added;
    }

    private boolean planExternalId(BulkSession s, long movieId, String source,
                                   String externalId, List<Object[]> rows) {
        if (isBlank(externalId)) {
            return false;
        }
        String id = truncate(externalId.trim(), 255);
        if (!s.externalIds.add(source + "|" + id)) {
            return false;
        }
        rows.add(new Object[]{movieId, source, id});
        return true;
    }

    private boolean planPeople(BulkSession s, long movieId, List<String> names,
                               String role, boolean withBillingOrder,
                               List<Object[]> rows) {
        boolean added = false;
        Set<String> seen = new HashSet<>();
        int billing = 0;
        for (String raw : names) {
            if (withBillingOrder && billing >= CAST_CAP) {
                break;
            }
            if (isBlank(raw)) {
                continue;
            }
            billing++;
            String name = truncate(raw.trim(), 255);
            String normalized = name.toLowerCase().replaceAll("\\s+", " ");
            if (!seen.add(normalized)) {
                continue;
            }
            Long personId = s.personByNormalized.get(normalized);
            if (personId != null
                    && s.moviePersonKeys.add(movieId + "|" + personId + "|" + role)) {
                rows.add(new Object[]{movieId, personId, role,
                        withBillingOrder ? billing : null, SOURCE});
                added = true;
            }
        }
        return added;
    }

    private boolean planGenres(BulkSession s, long movieId, WikidataFilm film,
                               List<Object[]> rows) {
        boolean added = false;
        Set<String> seen = new HashSet<>();
        for (String raw : film.genres()) {
            if (isBlank(raw) || !seen.add(raw.trim().toLowerCase())) {
                continue;
            }
            String name = truncate(raw.trim(), 100);
            Long genreId = s.genreByLowerName.get(name.toLowerCase());
            if (genreId != null
                    && s.movieGenreKeys.add(movieId + "|" + genreId)) {
                rows.add(new Object[]{movieId, genreId, SOURCE});
                added = true;
            }
        }
        return added;
    }

    /** Insert every person this batch references that the cache lacks. */
    private void ensurePeople(BulkSession s, List<Work> works) {
        Map<String, String> missing = new LinkedHashMap<>(); // normalized -> name
        for (Work work : works) {
            collectPeople(s, work.film().directors(), false, missing);
            collectPeople(s, work.film().cast(), true, missing);
        }
        if (missing.isEmpty()) {
            return;
        }
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder(
                "INSERT INTO person (name, normalized_name) VALUES ");
        boolean first = true;
        for (Map.Entry<String, String> e : missing.entrySet()) {
            sql.append(first ? "(?,?)" : ",(?,?)");
            first = false;
            args.add(e.getValue());
            args.add(e.getKey());
        }
        sql.append(" RETURNING id, normalized_name");
        jdbc.query(sql.toString(), (rs, row) -> {
            s.personByNormalized.putIfAbsent(rs.getString(2), rs.getLong(1));
            return null;
        }, args.toArray());
    }

    private void collectPeople(BulkSession s, List<String> names,
                               boolean withBillingOrder,
                               Map<String, String> missing) {
        int billing = 0;
        for (String raw : names) {
            if (withBillingOrder && billing >= CAST_CAP) {
                break;
            }
            if (isBlank(raw)) {
                continue;
            }
            billing++;
            String name = truncate(raw.trim(), 255);
            String normalized = name.toLowerCase().replaceAll("\\s+", " ");
            if (!s.personByNormalized.containsKey(normalized)) {
                missing.putIfAbsent(normalized, name);
            }
        }
    }

    private void ensureGenres(BulkSession s, List<Work> works) {
        Map<String, String> missing = new LinkedHashMap<>(); // lower -> name
        for (Work work : works) {
            Set<String> seen = new HashSet<>();
            for (String raw : work.film().genres()) {
                if (isBlank(raw) || !seen.add(raw.trim().toLowerCase())) {
                    continue;
                }
                String name = truncate(raw.trim(), 100);
                if (!s.genreByLowerName.containsKey(name.toLowerCase())) {
                    missing.putIfAbsent(name.toLowerCase(), name);
                }
            }
        }
        if (missing.isEmpty()) {
            return;
        }
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("INSERT INTO genre (name) VALUES ");
        boolean first = true;
        for (String name : missing.values()) {
            sql.append(first ? "(?)" : ",(?)");
            first = false;
            args.add(name);
        }
        sql.append(" ON CONFLICT (name) DO NOTHING RETURNING id, name");
        jdbc.query(sql.toString(), (rs, row) -> {
            s.genreByLowerName.putIfAbsent(rs.getString(2).toLowerCase(), rs.getLong(1));
            return null;
        }, args.toArray());
        // A concurrent insert could have won the conflict; fetch any
        // genre whose ID we still do not know.
        List<String> stillMissing = missing.keySet().stream()
                .filter(k -> !s.genreByLowerName.containsKey(k)).toList();
        if (!stillMissing.isEmpty()) {
            String placeholders = String.join(",",
                    stillMissing.stream().map(k -> "?").toList());
            jdbc.query("SELECT id, name FROM genre WHERE LOWER(name) IN ("
                            + placeholders + ")",
                    (rs, row) -> {
                        s.genreByLowerName.putIfAbsent(
                                rs.getString(2).toLowerCase(), rs.getLong(1));
                        return null;
                    }, stillMissing.toArray());
        }
    }

    /** Multi-row movie insert; returns tempId -> real id. */
    private Map<Long, Long> insertMovies(Map<Long, Movie> pendingCreates) {
        Map<Long, Long> realIds = new HashMap<>();
        if (pendingCreates.isEmpty()) {
            return realIds;
        }
        List<Map.Entry<Long, Movie>> withQid = new ArrayList<>();
        for (Map.Entry<Long, Movie> e : pendingCreates.entrySet()) {
            if (e.getValue().getWikidataQid() == null) {
                realIds.put(e.getKey(), insertMovieSingle(e.getValue()));
            } else {
                withQid.add(e);
            }
        }
        if (withQid.isEmpty()) {
            return realIds;
        }
        String columns = "(title, title_aliases, director, movie_cast, genre, "
                + "language, original_language, original_language_confidence, "
                + "release_date, release_status, tmdb_id, imdb_id, visibility_tier, "
                + "catalog_source, catalog_license, wikidata_qid, context_text, "
                + "quality_score, confidence_score)";
        String tuple = "(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)";
        List<Object> args = new ArrayList<>();
        StringBuilder sql = new StringBuilder("INSERT INTO movie ")
                .append(columns).append(" VALUES ");
        boolean first = true;
        for (Map.Entry<Long, Movie> e : withQid) {
            sql.append(first ? tuple : "," + tuple);
            first = false;
            args.addAll(movieArgs(e.getValue()));
        }
        sql.append(" RETURNING id, wikidata_qid");
        Map<String, Long> idByQid = new HashMap<>();
        jdbc.query(sql.toString(), (rs, row) -> {
            idByQid.put(rs.getString(2), rs.getLong(1));
            return null;
        }, args.toArray());
        for (Map.Entry<Long, Movie> e : withQid) {
            Long realId = idByQid.get(e.getValue().getWikidataQid());
            if (realId == null) {
                throw new IllegalStateException(
                        "movie insert returned no id for " + e.getValue().getWikidataQid());
            }
            realIds.put(e.getKey(), realId);
        }
        return realIds;
    }

    private long insertMovieSingle(Movie movie) {
        org.springframework.jdbc.support.KeyHolder keys =
                new org.springframework.jdbc.support.GeneratedKeyHolder();
        jdbc.update(connection -> {
            java.sql.PreparedStatement ps = connection.prepareStatement(
                    "INSERT INTO movie (title, title_aliases, director, movie_cast, "
                            + "genre, language, original_language, "
                            + "original_language_confidence, release_date, "
                            + "release_status, tmdb_id, imdb_id, visibility_tier, "
                            + "catalog_source, catalog_license, wikidata_qid, "
                            + "context_text, quality_score, confidence_score) "
                            + "VALUES (?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
                    new String[]{"id"});
            List<Object> args = movieArgs(movie);
            for (int i = 0; i < args.size(); i++) {
                ps.setObject(i + 1, args.get(i));
            }
            return ps;
        }, keys);
        return keys.getKey().longValue();
    }

    private static List<Object> movieArgs(Movie m) {
        // Truncate to V1 column widths so one over-long credit string
        // cannot fail a whole 500-film batch. Nulls stay null.
        List<Object> args = new ArrayList<>();
        args.add(truncate(m.getTitle(), 255));
        args.add(m.getTitleAliases());
        args.add(truncate(m.getDirector(), 255));
        args.add(truncate(m.getCast(), 1000));
        args.add(truncate(m.getGenre(), 255));
        args.add(m.getLanguage());
        args.add(m.getOriginalLanguage());
        args.add(m.getOriginalLanguageConfidence());
        args.add(sqlDate(m.getReleaseDate()));
        args.add(m.getReleaseStatus());
        args.add(m.getTmdbId());
        args.add(m.getImdbId());
        args.add(m.getVisibilityTier());
        args.add(m.getCatalogSource());
        args.add(m.getCatalogLicense());
        args.add(m.getWikidataQid());
        args.add(m.getContextText());
        args.add(m.getQualityScore());
        args.add(m.getConfidenceScore());
        return args;
    }

    private record SimpleRow(Long id, String title, LocalDate releaseDate, String director,
                             Integer tmdbId, String imdbId, String wikidataQid,
                             String visibilityTier) implements MovieDedupeRow {
        public Long getId() { return id; }
        public String getTitle() { return title; }
        public LocalDate getReleaseDate() { return releaseDate; }
        public String getDirector() { return director; }
        public Integer getTmdbId() { return tmdbId; }
        public String getImdbId() { return imdbId; }
        public String getWikidataQid() { return wikidataQid; }
        public String getVisibilityTier() { return visibilityTier; }
    }
}
