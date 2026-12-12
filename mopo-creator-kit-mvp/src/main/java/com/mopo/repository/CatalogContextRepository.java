package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read-only native queries over the AI-licensed catalog columns added by the
 * two-tier catalog build (worker A: visibility_tier / quality_score /
 * catalog_source / catalog_license / wikidata_qid / title_aliases /
 * context_text, migration V45 + movie_embedding).
 *
 * <p>LICENSING SEGREGATION (hard rule, Dec 11 2026): TMDB's free API terms ban
 * AI/ML use of TMDB data. Every query here therefore selects ONLY columns that
 * are safe to put in an AI prompt or an embedding:
 * <ul>
 *   <li>{@code context_text} — built exclusively from CC0 sources (Wikidata)
 *       and/or user-generated / MOPO-owned content;</li>
 *   <li>{@code title} / {@code release_date} — minimal identifying facts;</li>
 *   <li>tier/quality/license metadata used for filtering and enforcement.</li>
 * </ul>
 * TMDB-sourced columns (description/overview, tagline, poster_url, tmdb_rating,
 * popularity, director, cast, genre) are NEVER selected for prompt use. The one
 * exception is {@code genre} / {@code original_language} appearing in WHERE
 * clauses and {@code popularity} / {@code release_date} in ORDER BY of the candidate
 * retrieval below: it is an internal retrieval filter only (like a search
 * index), its values are never sent to a model. Genre facts reach a prompt
 * only when they are part of the CC0 {@code context_text} or derived from the
 * user's own activity (see CatalogContextService.tasteProfile).
 *
 * <p>Native SQL (rather than JPQL over entity fields) is deliberate: it keeps
 * this AI-grounding code compiling and degrading gracefully before worker A's
 * entity fields/migration land in a given environment — callers catch the
 * resulting SQL exception and fall back to legacy finders. Column names assume
 * standard snake_case mapping of the shared contract fields.
 *
 * <p>Legacy rows predate the tier columns, so {@code visibility_tier IS NULL}
 * is treated as display-tier everywhere below.
 */
public interface CatalogContextRepository extends Repository<Movie, Long> {

    /** CC0/user context record for one movie: [context_text, catalog_license, visibility_tier]. */
    @Query(value = "SELECT context_text, catalog_license, visibility_tier FROM movie WHERE id = :movieId",
            nativeQuery = true)
    List<Object[]> findContextByMovieId(@Param("movieId") Long movieId);

    /**
     * Display-tier candidates whose (internal-only) genre label matches a mood
     * keyword. Returns [id, title, release_date, context_text, catalog_license],
     * best quality first. Genre is a filter, never a selected/prompted field.
     */
    @Query(value = """
            SELECT id, title, release_date, context_text, catalog_license
            FROM movie
            WHERE (visibility_tier IS NULL OR visibility_tier = 'display')
              AND LOWER(genre) LIKE LOWER(CONCAT('%', :genreKeyword, '%'))
              AND (:language IS NULL OR original_language = :language)
            ORDER BY quality_score DESC NULLS LAST, popularity DESC NULLS LAST,
                     release_date DESC NULLS LAST, id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findDisplayCandidatesByGenre(@Param("genreKeyword") String genreKeyword,
                                                @Param("language") String language,
                                                @Param("limit") int limit);

    /**
     * Keyword retrieval over licensed text only (title, title_aliases,
     * context_text) within one visibility tier.
     * Returns [id, title, release_date, context_text, catalog_license].
     */
    @Query(value = """
            SELECT id, title, release_date, context_text, catalog_license
            FROM movie
            WHERE (visibility_tier = :tier OR (:tier = 'display' AND visibility_tier IS NULL))
              AND (LOWER(title) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(title_aliases, '')) LIKE LOWER(CONCAT('%', :keyword, '%'))
                   OR LOWER(COALESCE(context_text, '')) LIKE LOWER(CONCAT('%', :keyword, '%')))
            ORDER BY quality_score DESC NULLS LAST, popularity DESC NULLS LAST,
                     release_date DESC NULLS LAST, id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> searchContextByKeyword(@Param("keyword") String keyword,
                                          @Param("tier") String tier,
                                          @Param("limit") int limit);

    /** Top display-tier movies by catalog quality; backfill when genre retrieval is thin. */
    @Query(value = """
            SELECT id, title, release_date, context_text, catalog_license
            FROM movie
            WHERE (visibility_tier IS NULL OR visibility_tier = 'display')
              AND (:language IS NULL OR original_language = :language)
            ORDER BY quality_score DESC NULLS LAST, popularity DESC NULLS LAST,
                     release_date DESC NULLS LAST, id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findTopDisplayCandidates(@Param("language") String language,
                                            @Param("limit") int limit);

    // ─── pgvector retrieval (V46) ───
    // Cosine distance (<=>) over embeddings of context_text ONLY. These fail
    // cleanly (SQL exception) when the extension/column/embeddings are absent;
    // CatalogContextService catches that and falls back to keyword retrieval,
    // so a missing vector type can never break boot or the AI features.
    // The query vector is passed as a pgvector text literal "[v,v,...]".

    /** Vector similarity, DISPLAY tier only — recommendations / mood journey. */
    @Query(value = """
            SELECT m.id, m.title, m.release_date, m.context_text, m.catalog_license
            FROM movie m
            JOIN movie_embedding e ON e.movie_id = m.id AND e.model = :model
            WHERE e.embedding_vector IS NOT NULL
              AND (m.visibility_tier IS NULL OR m.visibility_tier = 'display')
              AND (:language IS NULL OR m.original_language = :language)
            ORDER BY e.embedding_vector <=> CAST(:queryVector AS vector)
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findSimilarDisplayTier(@Param("queryVector") String queryVector,
                                          @Param("model") String model,
                                          @Param("language") String language,
                                          @Param("limit") int limit);

    /** Vector similarity, display + context_only (never hidden) — factual/spoiler grounding. */
    @Query(value = """
            SELECT m.id, m.title, m.release_date, m.context_text, m.catalog_license
            FROM movie m
            JOIN movie_embedding e ON e.movie_id = m.id AND e.model = :model
            WHERE e.embedding_vector IS NOT NULL
              AND (m.visibility_tier IS NULL OR m.visibility_tier IN ('display', 'context_only'))
            ORDER BY e.embedding_vector <=> CAST(:queryVector AS vector)
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findSimilarAllVisibleTiers(@Param("queryVector") String queryVector,
                                              @Param("model") String model,
                                              @Param("limit") int limit);

    // ─── Embedding generation job ───

    /**
     * Next page of movies that have licensed context text, with the stored
     * content hash for this model (null when never embedded) so unchanged
     * rows can be skipped. Cursor-paged by movie id for resumability.
     * Returns [movie_id, context_text, catalog_license, content_hash].
     */
    @Query(value = """
            SELECT m.id, m.context_text, m.catalog_license, e.content_hash
            FROM movie m
            LEFT JOIN movie_embedding e ON e.movie_id = m.id AND e.model = :model
            WHERE m.context_text IS NOT NULL AND m.context_text <> ''
              AND (m.visibility_tier IS NULL OR m.visibility_tier <> 'hidden')
              AND m.id > :afterId
            ORDER BY m.id ASC
            LIMIT :limit
            """, nativeQuery = true)
    List<Object[]> findEmbeddingCandidates(@Param("model") String model,
                                           @Param("afterId") long afterId,
                                           @Param("limit") int limit);

    /** Upsert one embedding including the pgvector column. Fails if V46's vector column is absent. */
    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO movie_embedding
                (movie_id, model, model_version, dimension, embedding, embedding_vector, content_hash, updated_at)
            VALUES (:movieId, :model, :modelVersion, :dimension, :embeddingJson,
                    CAST(:embeddingJson AS vector), :contentHash, NOW())
            ON CONFLICT (movie_id, model) DO UPDATE SET
                model_version = EXCLUDED.model_version,
                dimension = EXCLUDED.dimension,
                embedding = EXCLUDED.embedding,
                embedding_vector = EXCLUDED.embedding_vector,
                content_hash = EXCLUDED.content_hash,
                updated_at = NOW()
            """, nativeQuery = true)
    int upsertEmbeddingWithVector(@Param("movieId") long movieId,
                                  @Param("model") String model,
                                  @Param("modelVersion") String modelVersion,
                                  @Param("dimension") int dimension,
                                  @Param("embeddingJson") String embeddingJson,
                                  @Param("contentHash") String contentHash);

    /** Upsert one embedding TEXT-only (no pgvector column in this environment). */
    @Modifying
    @Transactional
    @Query(value = """
            INSERT INTO movie_embedding
                (movie_id, model, model_version, dimension, embedding, content_hash, updated_at)
            VALUES (:movieId, :model, :modelVersion, :dimension, :embeddingJson, :contentHash, NOW())
            ON CONFLICT (movie_id, model) DO UPDATE SET
                model_version = EXCLUDED.model_version,
                dimension = EXCLUDED.dimension,
                embedding = EXCLUDED.embedding,
                content_hash = EXCLUDED.content_hash,
                updated_at = NOW()
            """, nativeQuery = true)
    int upsertEmbeddingTextOnly(@Param("movieId") long movieId,
                                @Param("model") String model,
                                @Param("modelVersion") String modelVersion,
                                @Param("dimension") int dimension,
                                @Param("embeddingJson") String embeddingJson,
                                @Param("contentHash") String contentHash);
}
