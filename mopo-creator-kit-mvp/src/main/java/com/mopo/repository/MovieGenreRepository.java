package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.MovieGenre;

@Repository
public interface MovieGenreRepository extends JpaRepository<MovieGenre, MovieGenre.MovieGenreId> {
    boolean existsByMovieIdAndGenreId(Long movieId, Long genreId);
    java.util.List<MovieGenre> findByMovieId(Long movieId);
}
