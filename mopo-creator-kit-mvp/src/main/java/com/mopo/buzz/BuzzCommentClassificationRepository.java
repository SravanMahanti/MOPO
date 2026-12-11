package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface BuzzCommentClassificationRepository extends JpaRepository<BuzzCommentClassification, Long> {

    List<BuzzCommentClassification> findByTrackedMovieIdAndClassifiedAtAfter(Long trackedMovieId, LocalDateTime after);
    List<BuzzCommentClassification> findByTrackedMovieIdAndClassifiedAtBetween(Long trackedMovieId, LocalDateTime from, LocalDateTime to);
    boolean existsByCommentSampleId(Long commentSampleId);
}
