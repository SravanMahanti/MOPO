package com.mopo.repository;

import com.mopo.entity.LiveEvent;
import com.mopo.entity.LiveEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LiveEventRepository extends JpaRepository<LiveEvent, Long> {

    /** Public feed: upcoming + live events, soonest first. */
    List<LiveEvent> findByStatusInOrderByScheduledAtAsc(List<LiveEventStatus> statuses);

    List<LiveEvent> findByMovieIdOrderByScheduledAtAsc(Long movieId);

    List<LiveEvent> findByMovieIdAndStatusInOrderByScheduledAtAsc(Long movieId, List<LiveEventStatus> statuses);

    List<LiveEvent> findByCreatedByIdOrderByScheduledAtDesc(Long createdById);
}
