package com.mopo.repository;

import com.mopo.entity.FanTheoryLike;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface FanTheoryLikeRepository extends JpaRepository<FanTheoryLike, Long> {

    Optional<FanTheoryLike> findByTheoryIdAndUserId(Long theoryId, Long userId);

    boolean existsByTheoryIdAndUserId(Long theoryId, Long userId);

    long countByTheoryId(Long theoryId);
}
