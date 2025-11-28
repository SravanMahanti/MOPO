package com.mopo.repository;

import com.mopo.entity.MovieRating;
import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovieRatingRepository extends JpaRepository<MovieRating, Long> {
    
    List<MovieRating> findByMovie(Movie movie);
    
    List<MovieRating> findByMovieOrderByRatingDesc(Movie movie);
    
    Optional<MovieRating> findByMovieAndSource(Movie movie, String source);
    
    @Query("SELECT AVG(r.rating) FROM MovieRating r WHERE r.movie = :movie")
    Double getAverageRatingByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT r FROM MovieRating r WHERE r.movie = :movie AND r.rating IS NOT NULL ORDER BY r.rating DESC")
    List<MovieRating> findTopRatingsByMovie(@Param("movie") Movie movie);
    
    List<MovieRating> findByIsTrendingTrue();
    
    @Query("SELECT r FROM MovieRating r WHERE r.movie = :movie ORDER BY r.lastUpdatedAt DESC")
    List<MovieRating> findLatestRatingsByMovie(@Param("movie") Movie movie);
}
