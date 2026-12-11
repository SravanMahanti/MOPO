package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzSourceVideoRepository extends JpaRepository<BuzzSourceVideo, Long> {

    Optional<BuzzSourceVideo> findByTrackedMovieIdAndYoutubeVideoId(Long trackedMovieId, String youtubeVideoId);
    List<BuzzSourceVideo> findByTrackedMovieIdOrderByPublishedAtDesc(Long trackedMovieId);
    List<BuzzSourceVideo> findByTrackedMovieIdAndRelevanceStatus(Long trackedMovieId, String relevanceStatus);
    long countByTrackedMovieId(Long trackedMovieId);
}
