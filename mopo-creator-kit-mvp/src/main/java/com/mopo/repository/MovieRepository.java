package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovieRepository extends JpaRepository<Movie, Long>, JpaSpecificationExecutor<Movie>, MovieRepositoryCustom {

    Optional<Movie> findByTitle(String title);

    /** At least one row with this exact title (safe when duplicates exist in legacy data). */
    boolean existsByTitle(String title);

    /** First match when duplicates exist. */
    Optional<Movie> findFirstByTitleOrderByIdAsc(String title);

    List<Movie> findByTitleContainingIgnoreCase(String title);

    /** Movies whose TMDB cast string contains the given name (verified-actor filmography). */
    List<Movie> findByCastContainingIgnoreCaseOrderByReleaseDateDesc(String name);

    /** Newest-first listing with NULL releaseDates LAST (R3-1, round-4 fix). Implemented in {@link MovieRepositoryCustomImpl} with the Criteria API — see that class for why the JPQL version failed on Postgres. */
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

    /** Recommendation/similar candidate pool: display-tier only (V45) — context_only/hidden never recommended. */
    @Query("SELECT m FROM Movie m WHERE LOWER(m.genre) LIKE LOWER(CONCAT('%', :genre, '%')) AND m.id <> :excludeId AND (m.visibilityTier IS NULL OR m.visibilityTier = 'display')")
    List<Movie> findByGenreContainingAndIdNot(@Param("genre") String genre, @Param("excludeId") Long excludeId);

    @Query("SELECT m FROM Movie m WHERE m.language = :language AND m.id <> :excludeId AND (m.visibilityTier IS NULL OR m.visibilityTier = 'display')")
    List<Movie> findByLanguageAndIdNot(@Param("language") String language, @Param("excludeId") Long excludeId);

    /** Movies whose comma-separated language list contains the given token (case-insensitive) — covers multi-language values like "English, Telugu". Used by the similar-movies finder (NB-8) so a Telugu source matches "Telugu" and "English, Telugu" rows alike. */
    @Query("SELECT m FROM Movie m WHERE LOWER(m.language) LIKE LOWER(CONCAT('%', :language, '%')) AND m.id <> :excludeId AND (m.visibilityTier IS NULL OR m.visibilityTier = 'display')")
    List<Movie> findByLanguageContainingAndIdNot(@Param("language") String language, @Param("excludeId") Long excludeId);

    @Query("SELECT m FROM Movie m WHERE m.id NOT IN :excludeIds AND (m.visibilityTier IS NULL OR m.visibilityTier = 'display') ORDER BY COALESCE(m.popularity, 0) DESC")
    List<Movie> findTopMoviesExcluding(@Param("excludeIds") List<Long> excludeIds);

    @Query("SELECT m FROM Movie m WHERE (m.visibilityTier IS NULL OR m.visibilityTier = 'display') ORDER BY COALESCE(m.popularity, 0) DESC")
    List<Movie> findAllByPopularity();

    @Query("SELECT DISTINCT m.genre FROM Movie m WHERE m.genre IS NOT NULL")
    List<String> findDistinctGenreStrings();

    @Query("SELECT DISTINCT m.language FROM Movie m WHERE m.language IS NOT NULL")
    List<String> findDistinctLanguageStrings();

    @Query("SELECT m FROM Movie m WHERE m.director = :director AND m.id <> :excludeId AND (m.visibilityTier IS NULL OR m.visibilityTier = 'display')")
    List<Movie> findByDirectorAndIdNot(@Param("director") String director, @Param("excludeId") Long excludeId);
}
