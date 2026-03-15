package com.mopo.repository;

import com.mopo.entity.FanTheory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FanTheoryRepository extends JpaRepository<FanTheory, Long> {

    List<FanTheory> findByOrderByCreatedAtDesc();

    List<FanTheory> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<FanTheory> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<FanTheory> findByOrderByLikeCountDesc();
}
