package com.mopo.repository;

import com.mopo.entity.MovieQuote;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovieQuoteRepository extends JpaRepository<MovieQuote, Long> {

    List<MovieQuote> findByMovieIdAndApprovedTrueOrderByCreatedAtDesc(Long movieId);
}
