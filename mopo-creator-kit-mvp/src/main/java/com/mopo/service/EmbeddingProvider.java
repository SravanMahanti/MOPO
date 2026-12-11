package com.mopo.service;

import java.util.Optional;

/**
 * Source of text embeddings for catalog retrieval (pgvector over
 * {@code movie_embedding}).
 *
 * <p>LICENSING: implementations must only ever be fed CC0 / user-generated /
 * MOPO-owned text ({@code movie.context_text}, mood/query text typed by the
 * user). Never embed TMDB overview/tagline/poster/rating data — TMDB's free
 * API terms ban AI/ML use. {@link CatalogContextService} is the choke point
 * that enforces this; do not call a provider directly with catalog fields.
 */
public interface EmbeddingProvider {

    /** Model identifier recorded on every movie_embedding row, e.g. "gemini-embedding-001". */
    String model();

    /** Model version recorded on every row (provider-side revision, may equal model()). */
    default String modelVersion() {
        return model();
    }

    /** Vector dimension produced; must match the pgvector column (V46: 768). */
    int dimension();

    /** True when embedding calls are enabled and configured. False = retrieval uses keyword fallback. */
    boolean isAvailable();

    /**
     * Embed one text. Returns empty when unavailable or the call fails —
     * callers must treat that as "fall back", never as an error worth
     * surfacing to a user.
     */
    Optional<float[]> embed(String text);
}
