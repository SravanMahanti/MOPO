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
import org.springframework.stereotype.Service;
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
                                        MovieVersionRepository movieVersionRepository) {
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
