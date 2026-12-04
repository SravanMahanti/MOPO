package com.mopo.repository;

import com.mopo.entity.MovieTrivia;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovieTriviaRepository extends JpaRepository<MovieTrivia, Long> {

    List<MovieTrivia> findByMovieIdAndApprovedTrueOrderByCreatedAtDesc(Long movieId);
}
