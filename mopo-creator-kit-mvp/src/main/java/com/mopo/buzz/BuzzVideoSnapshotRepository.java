package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface BuzzVideoSnapshotRepository extends JpaRepository<BuzzVideoSnapshot, Long> {

    List<BuzzVideoSnapshot> findBySourceVideoIdOrderByCapturedAtDesc(Long sourceVideoId);
    List<BuzzVideoSnapshot> findByTrackedMovieIdAndCapturedAtAfterOrderByCapturedAtAsc(Long trackedMovieId, LocalDateTime after);
    Optional<BuzzVideoSnapshot> findTopBySourceVideoIdOrderByCapturedAtDesc(Long sourceVideoId);
}
