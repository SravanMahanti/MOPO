package com.mopo.repository;

import com.mopo.entity.StudioBridgePost;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface StudioBridgePostRepository extends JpaRepository<StudioBridgePost, Long> {

    List<StudioBridgePost> findByMovieIdOrderByIsPinnedDescCreatedAtDesc(Long movieId);

    List<StudioBridgePost> findByStudioUserIdOrderByCreatedAtDesc(Long studioUserId);

    List<StudioBridgePost> findByMovieIdAndPostTypeOrderByCreatedAtDesc(Long movieId, String postType);

    List<StudioBridgePost> findByMovieIdAndIsExclusiveFalseOrderByCreatedAtDesc(Long movieId);

    long countByMovieId(Long movieId);

    long countByStudioUserId(Long studioUserId);
}
