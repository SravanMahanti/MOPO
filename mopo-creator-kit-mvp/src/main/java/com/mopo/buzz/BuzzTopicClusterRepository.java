package com.mopo.buzz;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface BuzzTopicClusterRepository extends JpaRepository<BuzzTopicCluster, Long> {

    List<BuzzTopicCluster> findByTrackedMovieIdOrderByCommentCountDesc(Long trackedMovieId);
}
