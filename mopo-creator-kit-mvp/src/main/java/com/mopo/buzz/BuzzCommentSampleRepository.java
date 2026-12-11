package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.time.LocalDateTime;

public interface BuzzCommentSampleRepository extends JpaRepository<BuzzCommentSample, Long> {

    boolean existsByYoutubeCommentId(String youtubeCommentId);
    List<BuzzCommentSample> findByTrackedMovieIdAndFetchedAtAfter(Long trackedMovieId, LocalDateTime after);
    List<BuzzCommentSample> findByRetentionExpiresAtBeforeAndTextPurgedFalse(LocalDateTime cutoff);
    long countByTrackedMovieIdAndFetchedAtAfter(Long trackedMovieId, LocalDateTime after);
    long countByTrackedMovieIdAndFetchedAtAfterAndDuplicateTrue(Long trackedMovieId, LocalDateTime after);
}
