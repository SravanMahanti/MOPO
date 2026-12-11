package com.mopo.repository;

import com.mopo.entity.Movie;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import jakarta.persistence.TypedQuery;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.CriteriaQuery;
import jakarta.persistence.criteria.Expression;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

/**
 * R3-1 regression fix (round 4).
 *
 * The round-3 fix used a JPQL @Query with null-guarded LIKE predicates
 * ({@code :q IS NULL OR LOWER(m.title) LIKE LOWER(CONCAT('%', :q, '%'))}).
 * On production Postgres that returns HTTP 400
 * "function lower(bytea) does not exist": Hibernate binds the NULL :q
 * parameter without a usable type, pgjdbc sends it as bytea, and Postgres
 * type-checks lower() at parse time — the ":q IS NULL" guard does not help
 * because short-circuiting happens after parsing. H2 tolerates the null
 * parameter, which is why the round-3 test passed and the bug shipped.
 *
 * This implementation builds the query with the Criteria API instead, so a
 * filter predicate is only added when its value is non-null/non-blank
 * (exactly like {@link MovieSpecifications#withFilters} — literal LIKE
 * patterns, never a null parameter inside LOWER/CONCAT). The NULLS-LAST
 * ordering is an explicit CASE expression, which Hibernate renders
 * verbatim into SQL on every dialect and does not depend on
 * null-precedence handling (Spring Data JPA 3.2 silently drops
 * Sort.NullHandling on Criteria queries, and an explicit JPQL
 * "NULLS LAST" is dropped by Hibernate 6.3 when it matches the dialect
 * default — both verified in round 3).
 */
@Repository
public class MovieRepositoryCustomImpl implements MovieRepositoryCustom {

    @PersistenceContext
    private EntityManager entityManager;

    @Override
    public Page<Movie> findNewest(String q, String genre, String language, Pageable pageable) {
        // Legacy callers are rails: display-tier only.
        return findNewest(q, genre, language, null, false, pageable);
    }

    @Override
    public Page<Movie> findNewest(String q, String genre, String language,
                                  String originalLanguage, boolean includeContextOnly,
                                  Pageable pageable) {
        CriteriaBuilder cb = entityManager.getCriteriaBuilder();

        CriteriaQuery<Movie> cq = cb.createQuery(Movie.class);
        Root<Movie> root = cq.from(Movie.class);
        Predicate where = MovieSpecifications
                .withFilters(q, genre, language, originalLanguage, includeContextOnly)
                .toPredicate(root, cq, cb);
        cq.where(where);
        cq.orderBy(
                cb.asc(nullsLastOrder(cb, root)),
                cb.desc(root.get("releaseDate")),
                cb.desc(root.get("id")));
        TypedQuery<Movie> query = entityManager.createQuery(cq);
        query.setFirstResult((int) pageable.getOffset());
        query.setMaxResults(pageable.getPageSize());

        CriteriaQuery<Long> countCq = cb.createQuery(Long.class);
        Root<Movie> countRoot = countCq.from(Movie.class);
        countCq.select(cb.count(countRoot));
        countCq.where(MovieSpecifications
                .withFilters(q, genre, language, originalLanguage, includeContextOnly)
                .toPredicate(countRoot, countCq, cb));
        long total = entityManager.createQuery(countCq).getSingleResult();

        return new PageImpl<>(query.getResultList(), pageable, total);
    }

    /** 0 for dated movies, 1 for dateless ones — ascending puts NULLs last. */
    private Expression<Integer> nullsLastOrder(CriteriaBuilder cb, Root<Movie> root) {
        return cb.<Integer>selectCase()
                .when(cb.isNull(root.get("releaseDate")), 1)
                .otherwise(0);
    }
}
