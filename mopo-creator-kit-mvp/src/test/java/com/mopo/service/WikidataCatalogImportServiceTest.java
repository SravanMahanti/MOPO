package com.mopo.service;

import com.mopo.dto.WikidataFilm;
import com.mopo.entity.Genre;
import com.mopo.entity.Movie;
import com.mopo.entity.MovieExternalId;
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
import com.mopo.service.WikidataCatalogImportService.ImportResult;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

/**
 * Wikidata context-tier import: normalization, fuzzy matching (never title
 * alone), classification, CC0-only context text, dry-run, idempotency.
 * Fixtures only — no network.
 */
@ExtendWith(MockitoExtension.class)
class WikidataCatalogImportServiceTest {

    @Mock private MovieRepository movieRepository;
    @Mock private WikidataMovieLookupRepository lookupRepository;
    @Mock private MovieFieldSourceRepository fieldSourceRepository;
    @Mock private MovieExternalIdRepository externalIdRepository;
    @Mock private PersonRepository personRepository;
    @Mock private MoviePersonRepository moviePersonRepository;
    @Mock private GenreRepository genreRepository;
    @Mock private MovieGenreRepository movieGenreRepository;
    @Mock private LanguageRepository languageRepository;
    @Mock private MovieLanguageRepository movieLanguageRepository;
    @Mock private MovieVersionRepository movieVersionRepository;
    @Mock private org.springframework.jdbc.core.JdbcTemplate jdbc;
    @Mock private org.springframework.transaction.PlatformTransactionManager transactionManager;

    private WikidataCatalogImportService service;

    @BeforeEach
    void setUp() {
        service = new WikidataCatalogImportService(
                movieRepository, lookupRepository, fieldSourceRepository,
                externalIdRepository, personRepository, moviePersonRepository,
                genreRepository, movieGenreRepository, languageRepository,
                movieLanguageRepository, movieVersionRepository, jdbc,
                transactionManager);
        lenient().when(transactionManager.getTransaction(any()))
                .thenReturn(mock(org.springframework.transaction.TransactionStatus.class));
        lenient().when(jdbc.queryForList(anyString())).thenReturn(List.of());
        // Normalized-table saves return the entity with a generated id,
        // like JPA; exists-checks/find default to absent (false/empty).
        AtomicLong personIds = new AtomicLong(1000);
        lenient().when(personRepository.save(any(Person.class))).thenAnswer(inv -> {
            Person person = inv.getArgument(0);
            person.setId(personIds.incrementAndGet());
            return person;
        });
        AtomicLong genreIds = new AtomicLong(2000);
        lenient().when(genreRepository.save(any(Genre.class))).thenAnswer(inv -> {
            Genre genre = inv.getArgument(0);
            genre.setId(genreIds.incrementAndGet());
            return genre;
        });
        lenient().when(externalIdRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(moviePersonRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(movieGenreRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(languageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(movieLanguageRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(movieVersionRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    private static WikidataFilm film(String qid, String title, String te, List<String> aliases,
                                     Integer year, List<String> directors, List<String> cast,
                                     Integer tmdbId, String imdbId) {
        return new WikidataFilm(qid, title, te, aliases,
                year == null ? null : year + "-01-01T00:00:00Z", year,
                directors, cast, List.of("drama film"), tmdbId, imdbId);
    }

    private static MovieDedupeRow row(long id, String title, Integer year, String director,
                                      Integer tmdbId, String imdbId, String qid) {
        return new MovieDedupeRow() {
            public Long getId() { return id; }
            public String getTitle() { return title; }
            public LocalDate getReleaseDate() {
                return year == null ? null : LocalDate.of(year, 6, 1);
            }
            public String getDirector() { return director; }
            public Integer getTmdbId() { return tmdbId; }
            public String getImdbId() { return imdbId; }
            public String getWikidataQid() { return qid; }
            public String getVisibilityTier() { return Movie.TIER_DISPLAY; }
        };
    }

    // ---- normalization ----

    @Test
    void normalizeFoldsTransliterationDigraphs() {
        assertEquals(WikidataCatalogImportService.normalize("Seethamma Vakitlo Sirimalle Chettu"),
                WikidataCatalogImportService.normalize("Sitamma Vakitlo Sirimalle Chettu"));
        assertEquals("bahubali", WikidataCatalogImportService.normalize("Baahubali"));
        assertEquals("bahubali", WikidataCatalogImportService.normalize("Bahubali"));
        assertEquals("sankarabarana m".replace(" ", ""),
                WikidataCatalogImportService.normalize("Shankarabharanam"));
        assertEquals("movie", WikidataCatalogImportService.normalize("The Movie!"));
        assertEquals("", WikidataCatalogImportService.normalize(null));
    }

    @Test
    void directorsOverlapHandlesInitialsAndMissing() {
        assertEquals(Boolean.TRUE, WikidataCatalogImportService.directorsOverlap(
                List.of("K. Viswanath"), "Kasinathuni Viswanath"));
        assertEquals(Boolean.FALSE, WikidataCatalogImportService.directorsOverlap(
                List.of("K. Viswanath"), "Dasari Narayana Rao"));
        assertNull(WikidataCatalogImportService.directorsOverlap(List.of(), "Someone"));
        assertNull(WikidataCatalogImportService.directorsOverlap(List.of("Someone"), null));
    }

    // ---- classification & scoring ----

    @Test
    void classifyRequiresFullMinimum() {
        WikidataFilm full = film("Q1", "Mayabazar", "మాయాబజార్", List.of(), 1957,
                List.of("K. V. Reddy"), List.of(), null, null);
        assertEquals(Movie.TIER_CONTEXT_ONLY, WikidataCatalogImportService.classify(full));

        // no variant/alias
        assertEquals(Movie.TIER_HIDDEN, WikidataCatalogImportService.classify(
                film("Q2", "Mayabazar", null, List.of(), 1957,
                        List.of("K. V. Reddy"), List.of(), null, null)));
        // no year
        assertEquals(Movie.TIER_HIDDEN, WikidataCatalogImportService.classify(
                film("Q3", "Mayabazar", "మాయాబజార్", List.of(), null,
                        List.of("K. V. Reddy"), List.of(), null, null)));
        // no people
        assertEquals(Movie.TIER_HIDDEN, WikidataCatalogImportService.classify(
                film("Q4", "Mayabazar", "మాయాబజార్", List.of(), 1957,
                        List.of(), List.of(), null, null)));
        // cast alone satisfies people; alias alone satisfies variant
        assertEquals(Movie.TIER_CONTEXT_ONLY, WikidataCatalogImportService.classify(
                film("Q5", "Mayabazar", null, List.of("Maya Bazar"), 1957,
                        List.of(), List.of("N. T. Rama Rao"), null, null)));
    }

    @Test
    void scoresAreBoundedAndMonotonic() {
        WikidataFilm rich = film("Q1", "Mayabazar", "మాయాబజార్", List.of("Maya Bazar"),
                1957, List.of("K. V. Reddy"), List.of("N. T. Rama Rao"), 123, "tt0050000");
        WikidataFilm bare = film("Q2", "Obscure", null, List.of(), null,
                List.of(), List.of(), null, null);
        assertTrue(WikidataCatalogImportService.qualityScore(rich) > 0.9);
        assertTrue(WikidataCatalogImportService.qualityScore(bare)
                < WikidataCatalogImportService.qualityScore(rich));
        assertTrue(WikidataCatalogImportService.confidenceScore(rich) <= 1.0);
        assertTrue(WikidataCatalogImportService.confidenceScore(bare) >= 0.5);
    }

    @Test
    void contextTextIsCc0OnlyAndEmbeddingReady() {
        WikidataFilm f = film("Q123", "Mayabazar", "మాయాబజార్", List.of("Maya Bazar"),
                1957, List.of("K. V. Reddy"), List.of("N. T. Rama Rao", "Savitri"),
                456, "tt0050000");
        String text = WikidataCatalogImportService.buildContextText(f);
        assertTrue(text.contains("Mayabazar (1957)"));
        assertTrue(text.contains("Directed by K. V. Reddy"));
        assertTrue(text.contains("Wikidata: Q123"));
        assertFalse(text.contains("456"), "TMDB id must not leak into context");
        assertFalse(text.contains("tt0050000"), "IMDb id must not leak into context");
    }

    @Test
    void toMovieSetsTierSourceLicenseAndNoDescription() {
        WikidataFilm f = film("Q123", "Mayabazar", "మాయాబజార్", List.of(), 1957,
                List.of("K. V. Reddy"), List.of("Savitri"), null, null);
        Movie m = WikidataCatalogImportService.toMovie(f, Movie.TIER_CONTEXT_ONLY);
        assertEquals(Movie.TIER_CONTEXT_ONLY, m.getVisibilityTier());
        assertEquals("wikidata", m.getCatalogSource());
        assertEquals("CC0", m.getCatalogLicense());
        assertEquals("Q123", m.getWikidataQid());
        assertEquals("te", m.getOriginalLanguage());
        assertEquals("released", m.getReleaseStatus());
        assertNull(m.getDescription(), "no synopsis may be fabricated/copied");
        assertNull(m.getPosterUrl());
        assertNotNull(m.getContextText());
    }

    // ---- matching / import ----

    @Test
    void dryRunMatchesByTmdbThenFuzzyAndNeverTitleAlone() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of(
                row(1, "Baahubali", 2015, "S. S. Rajamouli", 256040, null, null),
                row(2, "Mayabazar", 1957, "K. V. Reddy", null, null, null),
                row(3, "Remake Title", 1990, "Old Director", null, null, null),
                row(4, "Same Title", 2001, "Someone", null, null, null)));

        List<WikidataFilm> films = List.of(
                // TMDB ID match (title differs on purpose)
                film("Q10", "Bahubali: The Beginning", null, List.of(), 2015,
                        List.of("S. S. Rajamouli"), List.of(), 256040, null),
                // fuzzy strong: title+year+director (digraph-folded title)
                film("Q11", "Mayaabazaar", "మాయాబజార్", List.of(), 1957,
                        List.of("K V Reddy"), List.of(), null, null),
                // title+year but director mismatch => remake, net-new hidden
                film("Q12", "Remake Title", null, List.of(), 1990,
                        List.of("New Director"), List.of(), null, null),
                // title only (year differs, no director) => never matched
                film("Q13", "Same Title", null, List.of(), 1980,
                        List.of(), List.of(), null, null),
                // net-new context_only
                film("Q14", "Old Classic", "పాతది", List.of(), 1962,
                        List.of("Some Director"), List.of("Some Actor"), null, null));

        ImportResult r = service.importFilms(films, true);
        assertEquals(1, r.matchedByTmdbId());
        assertEquals(1, r.matchedFuzzyStrong());
        assertEquals(1, r.createdContextOnly());
        assertEquals(2, r.createdHidden());
        verify(movieRepository, never()).save(any());
        verify(fieldSourceRepository, never()).save(any());
        verify(externalIdRepository, never()).save(any());
        verify(personRepository, never()).save(any());
        verify(moviePersonRepository, never()).save(any());
        verify(genreRepository, never()).save(any());
        verify(movieGenreRepository, never()).save(any());
        verify(languageRepository, never()).save(any());
        verify(movieLanguageRepository, never()).save(any());
        verify(movieVersionRepository, never()).save(any());
    }

    @Test
    void importCreatesContextRecordAndLineageAndIsIdempotentByQid() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of());
        when(movieRepository.save(any(Movie.class))).thenAnswer(inv -> {
            Movie m = inv.getArgument(0);
            m.setId(99L);
            return m;
        });
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(false);

        WikidataFilm f = film("Q14", "Old Classic", "పాతది", List.of(), 1962,
                List.of("Some Director"), List.of("Some Actor"), null, null);
        ImportResult r = service.importFilms(List.of(f), false);
        assertEquals(1, r.createdContextOnly());

        ArgumentCaptor<Movie> captor = ArgumentCaptor.forClass(Movie.class);
        verify(movieRepository).save(captor.capture());
        assertEquals(Movie.TIER_CONTEXT_ONLY, captor.getValue().getVisibilityTier());
        assertEquals("Q14", captor.getValue().getWikidataQid());
        verify(fieldSourceRepository, atLeast(4)).save(any());

        // Second run: QID now in catalog => matched by QID, nothing created.
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of(
                row(99, "Old Classic", 1962, "Some Director", null, null, "Q14")));
        Movie existing = captor.getValue();
        when(movieRepository.findById(99L)).thenReturn(Optional.of(existing));
        ImportResult r2 = service.importFilms(List.of(f), false);
        assertEquals(1, r2.matchedByQid());
        assertEquals(0, r2.createdContextOnly() + r2.createdHidden());
    }

    @Test
    void matchedDisplayRecordIsLinkedNotOverwritten() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of(
                row(1, "Baahubali", 2015, "S. S. Rajamouli", 256040, null, null)));
        Movie display = new Movie();
        display.setId(1L);
        display.setTitle("Baahubali");
        display.setDescription("TMDB overview — must stay untouched");
        display.setVisibilityTier(Movie.TIER_DISPLAY);
        display.setOriginalLanguage("te");
        when(movieRepository.findById(1L)).thenReturn(Optional.of(display));
        when(movieRepository.save(any(Movie.class))).thenAnswer(inv -> inv.getArgument(0));
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(false);

        WikidataFilm f = film("Q10", "Baahubali", "బాహుబలి", List.of(), 2015,
                List.of("S. S. Rajamouli"), List.of("Prabhas"), 256040, null);
        ImportResult r = service.importFilms(List.of(f), false);

        assertEquals(1, r.matchedByTmdbId());
        assertEquals("TMDB overview — must stay untouched", display.getDescription());
        assertEquals(Movie.TIER_DISPLAY, display.getVisibilityTier());
        assertEquals("Q10", display.getWikidataQid());
        assertNotNull(display.getContextText());
        assertFalse(display.getContextText().contains("TMDB overview"));
    }

    @Test
    void namelessFilmIsSkippedNotCreated() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of());
        WikidataFilm f = film("Q99", null, null, List.of(), 1970,
                List.of("Someone"), List.of(), null, null);
        ImportResult r = service.importFilms(List.of(f), false);
        assertEquals(1, r.skippedNoTitle());
        verify(movieRepository, never()).save(any());
    }

    // ---- V45 normalized population ----

    @Test
    void importPopulatesExternalIdsAndNormalizedLinks() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of());
        when(movieRepository.save(any(Movie.class))).thenAnswer(inv -> {
            Movie m = inv.getArgument(0);
            m.setId(99L);
            return m;
        });
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(false);

        WikidataFilm f = new WikidataFilm("Q14", "Old Classic", "పాతది", List.of(),
                "1962-01-01T00:00:00Z", 1962,
                List.of("Some Director"), List.of("First Actor", "Second Actor"),
                List.of("drama film", "comedy film"), 4242, "tt0056000");
        ImportResult r = service.importFilms(List.of(f), false);
        assertEquals(1, r.createdContextOnly());

        // External IDs: wikidata QID, tmdb, imdb — identifiers only.
        ArgumentCaptor<MovieExternalId> ext = ArgumentCaptor.forClass(MovieExternalId.class);
        verify(externalIdRepository, times(3)).save(ext.capture());
        assertEquals(List.of("wikidata:Q14", "tmdb:4242", "imdb:tt0056000"),
                ext.getAllValues().stream()
                        .map(e -> e.getSource() + ":" + e.getExternalId()).toList());
        assertTrue(ext.getAllValues().stream().allMatch(e -> e.getMovieId() == 99L));

        // People: 1 director + 2 cast, cast billing order 1-based in order.
        ArgumentCaptor<Person> people = ArgumentCaptor.forClass(Person.class);
        verify(personRepository, times(3)).save(people.capture());
        assertEquals(List.of("some director", "first actor", "second actor"),
                people.getAllValues().stream().map(Person::getNormalizedName).toList());
        ArgumentCaptor<MoviePerson> links = ArgumentCaptor.forClass(MoviePerson.class);
        verify(moviePersonRepository, times(3)).save(links.capture());
        assertEquals("director", links.getAllValues().get(0).getRole());
        assertNull(links.getAllValues().get(0).getBillingOrder());
        assertEquals("actor", links.getAllValues().get(1).getRole());
        assertEquals(1, links.getAllValues().get(1).getBillingOrder());
        assertEquals("actor", links.getAllValues().get(2).getRole());
        assertEquals(2, links.getAllValues().get(2).getBillingOrder());
        assertTrue(links.getAllValues().stream()
                .allMatch(l -> l.getMovieId() == 99L && "wikidata".equals(l.getSource())));

        // Genres + links.
        verify(genreRepository, times(2)).save(any(Genre.class));
        ArgumentCaptor<MovieGenre> genreLinks = ArgumentCaptor.forClass(MovieGenre.class);
        verify(movieGenreRepository, times(2)).save(genreLinks.capture());
        assertTrue(genreLinks.getAllValues().stream().allMatch(g -> g.getMovieId() == 99L));

        // Language (te/Telugu) + original movie_language, primary.
        ArgumentCaptor<com.mopo.entity.Language> lang =
                ArgumentCaptor.forClass(com.mopo.entity.Language.class);
        verify(languageRepository).save(lang.capture());
        assertEquals("te", lang.getValue().getCode());
        assertEquals("Telugu", lang.getValue().getName());
        ArgumentCaptor<MovieLanguage> langLink = ArgumentCaptor.forClass(MovieLanguage.class);
        verify(movieLanguageRepository).save(langLink.capture());
        assertEquals(99L, langLink.getValue().getMovieId());
        assertEquals("te", langLink.getValue().getLanguageCode());
        assertEquals("original", langLink.getValue().getRole());
        assertTrue(langLink.getValue().isPrimary());

        // Original Telugu movie_version with release status.
        ArgumentCaptor<MovieVersion> version = ArgumentCaptor.forClass(MovieVersion.class);
        verify(movieVersionRepository).save(version.capture());
        assertEquals(99L, version.getValue().getMovieId());
        assertEquals("original", version.getValue().getVersionType());
        assertEquals("te", version.getValue().getLanguageCode());
        assertEquals("released", version.getValue().getReleaseStatus());
        assertEquals(LocalDate.of(1962, 1, 1), version.getValue().getReleaseDate());
    }

    @Test
    void matchedRecordLinkingAlsoPopulatesNormalized() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of(
                row(1, "Baahubali", 2015, "S. S. Rajamouli", 256040, null, null)));
        Movie display = new Movie();
        display.setId(1L);
        display.setTitle("Baahubali");
        display.setVisibilityTier(Movie.TIER_DISPLAY);
        display.setOriginalLanguage("te");
        display.setContextText("already there");
        display.setTitleAliases("బాహుబలి");
        display.setOriginalLanguageConfidence(0.95);
        display.setWikidataQid("Q10");
        when(movieRepository.findById(1L)).thenReturn(Optional.of(display));
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(true);

        WikidataFilm f = film("Q10", "Baahubali", "బాహుబలి", List.of(), 2015,
                List.of("S. S. Rajamouli"), List.of("Prabhas"), 256040, "tt2631186");
        ImportResult r = service.importFilms(List.of(f), false);

        assertEquals(1, r.matchedByTmdbId());
        // Movie row itself unchanged (no save), but normalized rows backfilled.
        verify(movieRepository, never()).save(any());
        verify(externalIdRepository, times(3)).save(any());
        verify(moviePersonRepository, times(2)).save(any());
        verify(movieGenreRepository, times(1)).save(any());
        verify(movieLanguageRepository, times(1)).save(any());
        verify(movieVersionRepository, times(1)).save(any());
        assertEquals(1, r.updatedExisting());
    }

    @Test
    void reimportIsIdempotentForNormalizedRows() {
        WikidataFilm f = new WikidataFilm("Q14", "Old Classic", "పాతది", List.of(),
                "1962-01-01T00:00:00Z", 1962,
                List.of("Some Director"), List.of("First Actor"),
                List.of("drama film"), 4242, "tt0056000");

        // First import creates the record + normalized rows.
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of());
        when(movieRepository.save(any(Movie.class))).thenAnswer(inv -> {
            Movie m = inv.getArgument(0);
            m.setId(99L);
            return m;
        });
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(false);
        service.importFilms(List.of(f), false);
        verify(externalIdRepository, times(3)).save(any());

        // Second import: QID matches; every unique key now exists, and
        // person/genre lookups find the rows created the first time.
        Movie existing = new Movie();
        existing.setId(99L);
        existing.setTitle("Old Classic");
        existing.setWikidataQid("Q14");
        existing.setContextText("ctx");
        existing.setTitleAliases("పాతది");
        existing.setOriginalLanguage("te");
        existing.setOriginalLanguageConfidence(0.95);
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of(
                row(99, "Old Classic", 1962, "Some Director", 4242, "tt0056000", "Q14")));
        when(movieRepository.findById(99L)).thenReturn(Optional.of(existing));
        when(fieldSourceRepository.existsByMovieIdAndFieldNameAndSource(
                anyLong(), anyString(), eq("wikidata"))).thenReturn(true);
        when(externalIdRepository.existsBySourceAndExternalId(anyString(), anyString()))
                .thenReturn(true);
        Person director = new Person("Some Director", "some director");
        director.setId(1001L);
        Person actor = new Person("First Actor", "first actor");
        actor.setId(1002L);
        when(personRepository.findFirstByNormalizedNameOrderByIdAsc("some director"))
                .thenReturn(Optional.of(director));
        when(personRepository.findFirstByNormalizedNameOrderByIdAsc("first actor"))
                .thenReturn(Optional.of(actor));
        when(moviePersonRepository.existsByMovieIdAndPersonIdAndRole(
                anyLong(), anyLong(), anyString())).thenReturn(true);
        Genre genre = new Genre("drama film");
        genre.setId(2001L);
        when(genreRepository.findFirstByNameIgnoreCase("drama film"))
                .thenReturn(Optional.of(genre));
        when(movieGenreRepository.existsByMovieIdAndGenreId(anyLong(), anyLong()))
                .thenReturn(true);
        when(languageRepository.existsById("te")).thenReturn(true);
        when(movieLanguageRepository.existsByMovieIdAndLanguageCodeAndRole(
                anyLong(), anyString(), anyString())).thenReturn(true);
        when(movieVersionRepository.existsByMovieIdAndVersionTypeAndLanguageCode(
                anyLong(), anyString(), anyString())).thenReturn(true);
        clearInvocations(movieRepository, fieldSourceRepository, externalIdRepository,
                personRepository, moviePersonRepository, genreRepository,
                movieGenreRepository, languageRepository, movieLanguageRepository,
                movieVersionRepository);

        ImportResult r2 = service.importFilms(List.of(f), false);
        assertEquals(1, r2.matchedByTmdbId(), "re-import matches existing record (TMDB ID first)");
        assertEquals(0, r2.createdContextOnly() + r2.createdHidden());
        assertEquals(0, r2.updatedExisting(), "nothing changed on re-import");
        verify(movieRepository, never()).save(any());
        verify(fieldSourceRepository, never()).save(any());
        verify(externalIdRepository, never()).save(any());
        verify(personRepository, never()).save(any());
        verify(moviePersonRepository, never()).save(any());
        verify(genreRepository, never()).save(any());
        verify(movieGenreRepository, never()).save(any());
        verify(languageRepository, never()).save(any());
        verify(movieLanguageRepository, never()).save(any());
        verify(movieVersionRepository, never()).save(any());
    }

    @Test
    void bulkImportPreloadsOnceAndBatchesWrites() {
        when(lookupRepository.findAllDedupeRows()).thenReturn(List.of());
        // RETURNING-id queries: person/genre/movie inserts.
        lenient().when(jdbc.query(contains("RETURNING id, normalized_name"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    org.springframework.jdbc.core.RowMapper<?> mapper = inv.getArgument(1);
                    Object[] args = java.util.Arrays.copyOfRange(inv.getArguments(), 2, inv.getArguments().length);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    long id = 5000;
                    for (int i = 1; i < args.length; i += 2) {
                        when(rs.getString(2)).thenReturn((String) args[i]);
                        when(rs.getLong(1)).thenReturn(++id);
                        mapper.mapRow(rs, 0);
                    }
                    return List.of();
                });
        lenient().when(jdbc.query(contains("RETURNING id, name"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    org.springframework.jdbc.core.RowMapper<?> mapper = inv.getArgument(1);
                    Object[] args = java.util.Arrays.copyOfRange(inv.getArguments(), 2, inv.getArguments().length);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    long id = 6000;
                    for (Object arg : args) {
                        when(rs.getString(2)).thenReturn((String) arg);
                        when(rs.getLong(1)).thenReturn(++id);
                        mapper.mapRow(rs, 0);
                    }
                    return List.of();
                });
        lenient().when(jdbc.query(contains("RETURNING id, wikidata_qid"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class)))
                .thenAnswer(inv -> {
                    org.springframework.jdbc.core.RowMapper<?> mapper = inv.getArgument(1);
                    Object[] args = java.util.Arrays.copyOfRange(inv.getArguments(), 2, inv.getArguments().length);
                    java.sql.ResultSet rs = mock(java.sql.ResultSet.class);
                    long id = 7000;
                    // wikidata_qid is arg index 15 of each 19-arg movie tuple.
                    for (int i = 15; i < args.length; i += 19) {
                        when(rs.getString(2)).thenReturn((String) args[i]);
                        when(rs.getLong(1)).thenReturn(++id);
                        mapper.mapRow(rs, 0);
                    }
                    return List.of();
                });

        List<WikidataFilm> films = List.of(
                film("Q14", "Old Classic", "పాతది", List.of(), 1962,
                        List.of("Some Director"), List.of("First Actor"), 4242, "tt0056000"),
                film("Q15", "Another Classic", "మరొకటి", List.of(), 1970,
                        List.of("Some Director"), List.of("First Actor"), null, null));
        java.util.List<Integer> progress = new java.util.ArrayList<>();
        ImportResult r = service.importFilmsBulk(films,
                (processed, partial) -> progress.add(processed));

        assertEquals(2, r.totalFilms());
        assertEquals(2, r.createdContextOnly());
        assertEquals(List.of(2), progress);
        // Catalog preload happens once for the whole run, not per chunk.
        verify(lookupRepository, times(1)).findAllDedupeRows();
        // Child rows go through multi-row VALUES inserts (one round trip
        // per table chunk), never batchUpdate/per-row repository saves.
        verify(jdbc, atLeast(4)).update(contains("ON CONFLICT"), any(Object[].class));
        verify(jdbc, never()).batchUpdate(anyString(), anyList());
        verify(movieRepository, never()).save(any());
        verify(personRepository, never()).save(any());
        verify(externalIdRepository, never()).save(any());
    }
}
