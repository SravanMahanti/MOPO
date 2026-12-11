package com.mopo.repository;

import com.mopo.entity.Movie;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class MovieSpecifications {

    private MovieSpecifications() {}

    /**
     * Legacy 3-arg filter. Delegates with originalLanguage=null and
     * includeContextOnly=false, so every existing caller (rails, dashboard,
     * B2C listing) is display-tier only and never sees context_only/hidden
     * rows.
     */
    public static Specification<Movie> withFilters(String query, String genre, String language) {
        return withFilters(query, genre, language, null, false);
    }

    /**
     * Two-tier catalog filter (V45).
     *
     * Visibility: "hidden" is ALWAYS excluded. "context_only" (old /
     * poster-less / basic CC0 records) is excluded unless
     * {@code includeContextOnly} is true — callers pass true for search,
     * false for dashboard/discover/rails. A NULL tier (legacy row that
     * somehow missed the V45 backfill) is treated as "display".
     *
     * {@code originalLanguage} is an EXACT match on the ISO 639-1 code
     * (e.g. "te"), case-insensitive. This is the correct Telugu filter:
     * the display {@code language} field is a comma-separated spoken-
     * language list, so filtering it for "Telugu" misses Telugu-original
     * films whose list doesn't contain that token (live: 3,777 shown vs
     * ~4,140 imported). {@code language} keeps its old LIKE semantics for
     * backward compatibility.
     *
     * The free-text {@code query} also matches {@code titleAliases}, so a
     * context-tier film is findable by its alternate/transliterated title.
     */
    public static Specification<Movie> withFilters(String query, String genre, String language,
                                                   String originalLanguage,
                                                   boolean includeContextOnly) {
        return (root, criteriaQuery, cb) -> {
            List<Predicate> predicates = new ArrayList<>();

            // Visibility tier (always applied).
            if (includeContextOnly) {
                predicates.add(cb.or(
                        cb.isNull(root.get("visibilityTier")),
                        root.get("visibilityTier").in(Movie.TIER_DISPLAY, Movie.TIER_CONTEXT_ONLY)));
            } else {
                predicates.add(cb.or(
                        cb.isNull(root.get("visibilityTier")),
                        cb.equal(root.get("visibilityTier"), Movie.TIER_DISPLAY)));
            }

            if (query != null && !query.isBlank()) {
                String pattern = "%" + query.toLowerCase() + "%";
                predicates.add(cb.or(
                        cb.like(cb.lower(root.get("title")), pattern),
                        cb.like(cb.lower(root.get("titleAliases")), pattern),
                        cb.like(cb.lower(root.get("cast")), pattern),
                        cb.like(cb.lower(root.get("director")), pattern),
                        cb.like(cb.lower(root.get("description")), pattern)
                ));
            }

            if (genre != null && !genre.isBlank()) {
                predicates.add(
                        cb.like(cb.lower(root.get("genre")), "%" + genre.toLowerCase() + "%")
                );
            }

            if (language != null && !language.isBlank()) {
                predicates.add(
                        cb.like(cb.lower(root.get("language")), "%" + language.toLowerCase() + "%")
                );
            }

            if (originalLanguage != null && !originalLanguage.isBlank()) {
                predicates.add(cb.equal(
                        cb.lower(root.get("originalLanguage")),
                        originalLanguage.trim().toLowerCase()));
            }

            return cb.and(predicates.toArray(new Predicate[0]));
        };
    }
}
