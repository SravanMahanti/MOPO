package com.mopo.repository;

import com.mopo.entity.BoxOfficePrediction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface BoxOfficePredictionRepository extends JpaRepository<BoxOfficePrediction, Long> {

    @Query("SELECT bop FROM BoxOfficePrediction bop WHERE bop.movieId = :movieId ORDER BY bop.predictedAt DESC")
    List<BoxOfficePrediction> findByMovieIdOrderByPredictedAtDesc(@Param("movieId") Long movieId);

    @Query("SELECT bop FROM BoxOfficePrediction bop WHERE bop.requestedBy = :userId ORDER BY bop.predictedAt DESC")
    List<BoxOfficePrediction> findByRequestedByOrderByPredictedAtDesc(@Param("userId") Long userId);
}
