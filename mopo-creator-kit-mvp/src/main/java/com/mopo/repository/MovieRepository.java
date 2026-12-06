package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovieRepository extends JpaRepository<Movie, Long>, JpaSpecificationExecutor<Movie> {

    Optional<Movie> findByTitle(String title);

    /** At least one row with this exact title (safe when duplicates exist in legacy data). */
    boolean existsByTitle(String title);

    /** First match when duplicates exist. */
    Optional<Movie> findFirstByTitleOrderByIdAsc(String title);

    List<Movie> findByTitleContainingIgnoreCase(String title);

    /** Movies whose TMDB cast string contains the given name (verified-actor filmography). */
    List<Movie> findByCastContainingIgnoreCaseOrderByReleaseDateDesc(String name);

    /**
     * Newest-first listing with NULL releaseDates LAST (R3-1).
     * The generic Specification + Pageable path cannot express this: Spring
     * Data JPA 3.2 silently drops Sort.NullHandling on Criteria queries
     * (verified: Sort.Order.with(NULLS_LAST) and JpaSort.JpaOrder.with()
     * both still return nulls first on Postgres, which defaults to NULLS
     * FIRST on DESC). An explicit JPQL ORDER BY ... NULLS LAST is ALSO not
     * enough on its own — Hibernate 6.3 omits the null clause when it
     * matches the dialect default, so the ordering below uses an explicit
     * CASE expression instead: it is rendered verbatim into SQL on every
     * dialect and does not depend on null-precedence handling at all.
     * Filter predicates mirror MovieSpecifications.withFilters exactly
     * (LIKE %...% on title/cast/director/description, genre, language);
     * blank params must be passed as null by the caller. Callers must pass
     * an UNSORTED Pageable — the ORDER BY here governs.
     */
    @Query("SELECT m FROM Movie m WHERE "
            + "(:q IS NULL OR LOWER(m.title) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(m.cast) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(m.director) LIKE LOWER(CONCAT('%', :q, '%')) "
            + "OR LOWER(m.description) LIKE LOWER(CONCAT('%', :q, '%'))) "
            + "AND (:genre IS NULL OR LOWER(m.genre) LIKE LOWER(CONCAT('%', :genre, '%'))) "
            + "AND (:language IS NULL OR LOWER(m.language) LIKE LOWER(CONCAT('%', :language, '%'))) "
            + "ORDER BY CASE WHEN m.releaseDate IS NULL THEN 1 ELSE 0 END ASC, m.releaseDate DESC, m.id DESC")
    Page<Movie> findNewest(@Param("q") String q,
                           @Param("genre") String genre,
                           @Param("language") String language,
                           Pageable pageable);

    List<Movie> findByLanguage(String language);

    /** Number of movies whose TMDB original language is the given ISO 639-1 code (e.g. "te"). */
    long countByOriginalLanguage(String originalLanguage);

    List<Movie> findByGenreContainingIgnoreCase(String genre);

    @Query("SELECT m FROM Movie m ORDER BY m.releaseDate DESC")
    List<Movie> findAllOrderByReleaseDateDesc();

    @Query("SELECT m FROM Movie m WHERE m.releaseDate <= CURRENT_DATE ORDER BY m.releaseDate DESC")
    List<Movie> findReleasedMovies();

    Optional<Movie> findByTmdbId(Integer tmdbId);

    boolean existsByTmdbId(Integer tmdbId);

    /** All movies whose TMDB id is in the given set — one query per page of imports, not one per movie. */
    List<Movie> findAllByTmdbIdIn(java.util.Collection<Integer> tmdbIds);

    Optional<Movie> findFirstByTmdbIdOrderByIdAsc(Integer tmdbId);

    Optional<Movie> findByImdbId(String imdbId);

    @Query("SELECT m FROM Movie m WHERE LOWER(m.genre) LIKE LOWER(CONCAT('%', :genre, '%')) AND m.id <> :excludeId")
    List<Movie> findByGenreContainingAndIdNot(@Param("genre") String genre, @Param("excludeId") Long excludeId);

    @Query("SELECT m FROM Movie m WHERE m.language = :language AND m.id <> :excludeId")
    List<Movie> findByLanguageAndIdNot(@Param("language") String language, @Param("excludeId") Long excludeId);

    @Query("SELECT m FROM Movie m WHERE m.id NOT IN :excludeIds ORDER BY COALESCE(m.popularity, 0) DESC")
    List<Movie> findTopMoviesExcluding(@Param("excludeIds") List<Long> excludeIds);

    @Query("SELECT m FROM Movie m ORDER BY COALESCE(m.popularity, 0) DESC")
    List<Movie> findAllByPopularity();

    @Query("SELECT DISTINCT m.genre FROM Movie m WHERE m.genre IS NOT NULL")
    List<String> findDistinctGenreStrings();

    @Query("SELECT DISTINCT m.language FROM Movie m WHERE m.language IS NOT NULL")
    List<String> findDistinctLanguageStrings();

    @Query("SELECT m FROM Movie m WHERE m.director = :director AND m.id <> :excludeId")
    List<Movie> findByDirectorAndIdNot(@Param("director") String director, @Param("excludeId") Long excludeId);
}
