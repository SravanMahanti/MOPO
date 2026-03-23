package com.mopo.repository;

import com.mopo.entity.FanSignal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FanSignalRepository extends JpaRepository<FanSignal, Long> {

    Optional<FanSignal> findByUserIdAndMovieIdAndSignalType(Long userId, Long movieId, String signalType);

    List<FanSignal> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    long countByMovieIdAndSignalType(Long movieId, String signalType);

    @Query("SELECT fs.signalType, COUNT(fs) FROM FanSignal fs WHERE fs.movieId = :movieId GROUP BY fs.signalType")
    List<Object[]> countSignalsByTypeForMovie(@Param("movieId") Long movieId);

    @Query("SELECT fs.movieId, COUNT(fs) FROM FanSignal fs GROUP BY fs.movieId ORDER BY COUNT(fs) DESC")
    List<Object[]> findTopSignaledMovies();

    boolean existsByUserIdAndMovieIdAndSignalType(Long userId, Long movieId, String signalType);
}
