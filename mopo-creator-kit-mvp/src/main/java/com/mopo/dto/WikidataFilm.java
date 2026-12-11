package com.mopo.dto;

import java.util.List;

/**
 * One Telugu-original film from Wikidata (CC0), as produced by
 * scripts/wikidata_telugu_dry_run.py. All fields are CC0-sourced; tmdbId /
 * imdbId are identifiers only (no TMDB/IMDb metadata is ever imported —
 * TMDB's terms ban AI/ML use of its metadata, IMDb datasets are
 * non-commercial).
 */
public record WikidataFilm(
        String qid,
        String title,
        String teluguTitle,
        List<String> aliases,
        String releaseDate,
        Integer year,
        List<String> directors,
        List<String> cast,
        List<String> genres,
        Integer tmdbId,
        String imdbId) {

    public WikidataFilm {
        aliases = aliases == null ? List.of() : List.copyOf(aliases);
        directors = directors == null ? List.of() : List.copyOf(directors);
        cast = cast == null ? List.of() : List.copyOf(cast);
        genres = genres == null ? List.of() : List.copyOf(genres);
    }

    /** Best available display title: English label, else Telugu label. */
    public String bestTitle() {
        if (title != null && !title.isBlank()) {
            return title;
        }
        return (teluguTitle != null && !teluguTitle.isBlank()) ? teluguTitle : null;
    }

    public boolean hasVariant() {
        return (teluguTitle != null && !teluguTitle.isBlank()) || !aliases.isEmpty();
    }

    public boolean hasPeople() {
        return !directors.isEmpty() || !cast.isEmpty();
    }
}
