package com.mopo.repository;

import com.mopo.entity.FanBadge;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanBadgeRepository extends JpaRepository<FanBadge, Long> {

    List<FanBadge> findByUserIdOrderByEarnedAtDesc(Long userId);

    boolean existsByUserIdAndBadgeType(Long userId, String badgeType);

    long countByUserId(Long userId);
}
