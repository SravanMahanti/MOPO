package com.mopo.repository;

import com.mopo.entity.DiscussionThread;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DiscussionThreadRepository extends JpaRepository<DiscussionThread, Long> {

    List<DiscussionThread> findByOrderByIsPinnedDescCreatedAtDesc();

    List<DiscussionThread> findByCategoryOrderByCreatedAtDesc(String category);

    List<DiscussionThread> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<DiscussionThread> findByCreatorIdOrderByCreatedAtDesc(Long creatorId);

    long countByCategory(String category);
}
