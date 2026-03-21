package com.mopo.repository;

import com.mopo.entity.SceneReaction;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SceneReactionRepository extends JpaRepository<SceneReaction, Long> {

    List<SceneReaction> findByMovieId(Long movieId);

    List<SceneReaction> findByMovieIdAndUserId(Long movieId, Long userId);

    long countByMovieId(Long movieId);
}
