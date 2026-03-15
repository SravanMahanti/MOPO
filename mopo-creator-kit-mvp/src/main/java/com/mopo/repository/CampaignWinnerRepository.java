package com.mopo.repository;

import com.mopo.entity.CampaignWinner;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CampaignWinnerRepository extends JpaRepository<CampaignWinner, Long> {

    List<CampaignWinner> findByCampaignIdOrderByRankAsc(Long campaignId);

    boolean existsByCampaignIdAndUserId(Long campaignId, Long userId);

    long countByCampaignId(Long campaignId);

    List<CampaignWinner> findByUserIdOrderBySelectedAtDesc(Long userId);
}
