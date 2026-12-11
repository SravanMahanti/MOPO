package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDate;

public interface BuzzBriefRepository extends JpaRepository<BuzzBrief, Long> {

    Optional<BuzzBrief> findTopByTrackedMovieIdAndBriefDateOrderByCreatedAtDesc(Long trackedMovieId, LocalDate briefDate);
    List<BuzzBrief> findByTrackedMovieIdOrderByBriefDateDesc(Long trackedMovieId);
}
