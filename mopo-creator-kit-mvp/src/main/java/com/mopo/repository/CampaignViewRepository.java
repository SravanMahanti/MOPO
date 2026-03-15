package com.mopo.repository;

import com.mopo.entity.CampaignView;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CampaignViewRepository extends JpaRepository<CampaignView, Long> {

    long countByCampaignId(Long campaignId);

    @Query("SELECT COUNT(DISTINCT v.user.id) FROM CampaignView v WHERE v.campaign.id = :campaignId AND v.user IS NOT NULL")
    long countDistinctUsersByCampaignId(@Param("campaignId") Long campaignId);

    @Query("SELECT CAST(v.viewedAt AS DATE), COUNT(v) " +
           "FROM CampaignView v WHERE v.campaign.id = :campaignId " +
           "GROUP BY CAST(v.viewedAt AS DATE) ORDER BY CAST(v.viewedAt AS DATE)")
    List<Object[]> countDailyViews(@Param("campaignId") Long campaignId);

    @Query("SELECT EXTRACT(HOUR FROM v.viewedAt), COUNT(v) " +
           "FROM CampaignView v WHERE v.campaign.id = :campaignId " +
           "GROUP BY EXTRACT(HOUR FROM v.viewedAt) ORDER BY EXTRACT(HOUR FROM v.viewedAt)")
    List<Object[]> countHourlyViews(@Param("campaignId") Long campaignId);
}
