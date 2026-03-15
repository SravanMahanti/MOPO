package com.mopo.repository;

import com.mopo.entity.FanReward;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanRewardRepository extends JpaRepository<FanReward, Long> {

    List<FanReward> findByActiveTrueOrderByPointsCostAsc();

    boolean existsByName(String name);
}
