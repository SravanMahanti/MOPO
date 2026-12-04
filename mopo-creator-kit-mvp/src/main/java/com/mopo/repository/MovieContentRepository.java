package com.mopo.repository;

import com.mopo.entity.MovieContent;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovieContentRepository extends JpaRepository<MovieContent, Long> {
    List<MovieContent> findByMovieIdOrderByCreatedAtDesc(Long movieId);
}
