package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/**
 * Lookup finders for the Wikidata catalog import. Kept separate from
 * {@link MovieRepository} so the import pipeline does not contend with
 * edits to the main repository. Multiple Spring Data repositories over the
 * same entity are fine.
 */
@Repository
public interface WikidataMovieLookupRepository extends JpaRepository<Movie, Long> {

    Optional<Movie> findByWikidataQid(String wikidataQid);

    /**
     * Lightweight projection of every catalog row for in-memory dedupe
     * (TMDB ID -> QID -> IMDb ID -> fuzzy title+year+director). The catalog
     * is a few thousand rows; one projection query beats thousands of
     * per-film lookups.
     */
    @Query("SELECT m.id AS id, m.title AS title, m.releaseDate AS releaseDate, "
            + "m.director AS director, m.tmdbId AS tmdbId, m.imdbId AS imdbId, "
            + "m.wikidataQid AS wikidataQid, m.visibilityTier AS visibilityTier "
            + "FROM Movie m")
    List<MovieDedupeRow> findAllDedupeRows();

    interface MovieDedupeRow {
        Long getId();
        String getTitle();
        LocalDate getReleaseDate();
        String getDirector();
        Integer getTmdbId();
        String getImdbId();
        String getWikidataQid();
        String getVisibilityTier();
    }
}
