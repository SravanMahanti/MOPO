package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzQueryRepository extends JpaRepository<BuzzQuery, Long> {

    List<BuzzQuery> findByTrackedMovieIdOrderByIdAsc(Long trackedMovieId);
    List<BuzzQuery> findByTrackedMovieIdAndActiveTrueOrderByIdAsc(Long trackedMovieId);
}
