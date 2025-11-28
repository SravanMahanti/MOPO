package com.mopo.repository;

import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;
import java.util.List;
import java.util.Optional;

@Repository
public interface MovieRepository extends JpaRepository<Movie, Long> {
    
    Optional<Movie> findByTitle(String title);
    
    List<Movie> findByTitleContainingIgnoreCase(String title);
    
    List<Movie> findByLanguage(String language);
    
    List<Movie> findByGenreContainingIgnoreCase(String genre);
    
    @Query("SELECT m FROM Movie m ORDER BY m.releaseDate DESC")
    List<Movie> findAllOrderByReleaseDateDesc();
    
    @Query("SELECT m FROM Movie m WHERE m.releaseDate <= CURRENT_DATE ORDER BY m.releaseDate DESC")
    List<Movie> findReleasedMovies();
}
