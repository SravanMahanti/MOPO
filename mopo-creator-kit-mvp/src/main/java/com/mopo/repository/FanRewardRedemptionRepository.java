package com.mopo.repository;

import com.mopo.entity.FanRewardRedemption;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanRewardRedemptionRepository extends JpaRepository<FanRewardRedemption, Long> {

    List<FanRewardRedemption> findByUserIdOrderByRedeemedAtDesc(Long userId);

    boolean existsByUserIdAndRewardId(Long userId, Long rewardId);

    long countByUserId(Long userId);
}
