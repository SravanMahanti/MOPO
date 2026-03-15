package com.mopo.repository;

import com.mopo.entity.MoviePoll;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface MoviePollRepository extends JpaRepository<MoviePoll, Long> {

    List<MoviePoll> findByIsActiveTrueOrderByCreatedAtDesc();

    List<MoviePoll> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<MoviePoll> findByCreatorIdOrderByCreatedAtDesc(Long creatorId);

    long countByIsActiveTrue();
}
