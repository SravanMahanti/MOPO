package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzCuratedEmbedRepository extends JpaRepository<BuzzCuratedEmbed, Long> {

    List<BuzzCuratedEmbed> findByTrackedMovieIdOrderByCreatedAtDesc(Long trackedMovieId);
    List<BuzzCuratedEmbed> findByTrackedMovieIdAndStatusOrderByCreatedAtDesc(Long trackedMovieId, String status);
    boolean existsByTrackedMovieIdAndStatusId(Long trackedMovieId, String statusId);
    List<BuzzCuratedEmbed> findByStatus(String status);
}
