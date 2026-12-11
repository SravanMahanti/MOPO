package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * Custom movie queries that cannot be expressed through the derived-query
 * or {@link org.springframework.data.jpa.domain.Specification} path.
 */
public interface MovieRepositoryCustom {

    /**
     * Newest-first listing with NULL releaseDates LAST.
     * Filter predicates mirror {@link MovieSpecifications#withFilters} exactly
     * (LIKE %...% on title/cast/director/description, genre, language).
     * Blank params must be passed as null by the caller. Callers must pass
     * an UNSORTED Pageable — the ORDER BY here governs.
     */
    Page<Movie> findNewest(String q, String genre, String language, Pageable pageable);

    /**
     * Two-tier variant (V45): exact originalLanguage match plus visibility
     * tier. includeContextOnly=false (rails) returns display-tier only;
     * true (search) also returns context_only. "hidden" is never returned.
     */
    Page<Movie> findNewest(String q, String genre, String language,
                           String originalLanguage, boolean includeContextOnly,
                           Pageable pageable);
}
