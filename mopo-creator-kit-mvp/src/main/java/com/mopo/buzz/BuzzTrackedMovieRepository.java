package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzTrackedMovieRepository extends JpaRepository<BuzzTrackedMovie, Long> {

    List<BuzzTrackedMovie> findByActiveTrueOrderByCreatedAtDesc();
    List<BuzzTrackedMovie> findAllByOrderByCreatedAtDesc();
    Optional<BuzzTrackedMovie> findByMovieId(Long movieId);
}
