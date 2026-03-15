package com.mopo.repository;

import com.mopo.entity.Campaign;
import com.mopo.entity.CampaignStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface CampaignRepository extends JpaRepository<Campaign, Long> {

    List<Campaign> findByCreatedByIdOrderByCreatedAtDesc(Long userId);

    List<Campaign> findByStatusOrderByStartDateDesc(CampaignStatus status);

    List<Campaign> findByStatusInOrderByStartDateDesc(List<CampaignStatus> statuses);

    @Query("SELECT c FROM Campaign c WHERE c.status = 'ACTIVE' AND " +
           "(c.startDate IS NULL OR c.startDate <= CURRENT_TIMESTAMP) AND " +
           "(c.endDate IS NULL OR c.endDate > CURRENT_TIMESTAMP) " +
           "ORDER BY c.startDate DESC")
    List<Campaign> findLiveCampaigns();

    long countByCreatedById(Long userId);

    @Query("SELECT c FROM Campaign c WHERE c.status IN :statuses AND c.createdBy.id = :userId ORDER BY c.createdAt DESC")
    List<Campaign> findByCreatedByIdAndStatusIn(@Param("userId") Long userId, @Param("statuses") List<CampaignStatus> statuses);
}
