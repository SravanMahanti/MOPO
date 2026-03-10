package com.mopo.repository;

import com.mopo.entity.FilmMetadata;
import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface FilmMetadataRepository extends JpaRepository<FilmMetadata, Long> {
    Optional<FilmMetadata> findByMovie(Movie movie);
    Optional<FilmMetadata> findByImdbId(String imdbId);
}

