package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface BuzzAlertRepository extends JpaRepository<BuzzAlert, Long> {

    List<BuzzAlert> findByTrackedMovieIdOrderByCreatedAtDesc(Long trackedMovieId);
    boolean existsByTrackedMovieIdAndAlertTypeAndCreatedAtAfter(Long trackedMovieId, String alertType, LocalDateTime after);
}
