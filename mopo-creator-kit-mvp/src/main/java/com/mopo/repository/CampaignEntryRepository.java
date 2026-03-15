package com.mopo.repository;

import com.mopo.entity.CampaignEntry;
import com.mopo.entity.EntryActionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface CampaignEntryRepository extends JpaRepository<CampaignEntry, Long> {

    List<CampaignEntry> findByCampaignIdAndUserId(Long campaignId, Long userId);

    Optional<CampaignEntry> findByCampaignIdAndUserIdAndActionType(Long campaignId, Long userId, EntryActionType actionType);

    boolean existsByCampaignIdAndUserId(Long campaignId, Long userId);

    long countByCampaignId(Long campaignId);

    @Query("SELECT COALESCE(SUM(e.entriesEarned), 0) FROM CampaignEntry e WHERE e.campaign.id = :campaignId AND e.user.id = :userId")
    int sumEntriesByCampaignAndUser(@Param("campaignId") Long campaignId, @Param("userId") Long userId);

    @Query("SELECT DISTINCT e.user.id FROM CampaignEntry e WHERE e.campaign.id = :campaignId")
    List<Long> findDistinctUserIdsByCampaignId(@Param("campaignId") Long campaignId);

    @Query("SELECT COUNT(DISTINCT e.user.id) FROM CampaignEntry e WHERE e.campaign.id = :campaignId")
    long countDistinctUsersByCampaignId(@Param("campaignId") Long campaignId);

    @Query("SELECT COALESCE(SUM(e.entriesEarned), 0) FROM CampaignEntry e WHERE e.campaign.id = :campaignId")
    long sumAllEntriesByCampaignId(@Param("campaignId") Long campaignId);

    @Query("SELECT e.actionType, COUNT(e) FROM CampaignEntry e WHERE e.campaign.id = :campaignId GROUP BY e.actionType")
    List<Object[]> countEntriesByActionType(@Param("campaignId") Long campaignId);

    @Query("SELECT CAST(e.enteredAt AS DATE), COUNT(DISTINCT e.user.id) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "GROUP BY CAST(e.enteredAt AS DATE) ORDER BY CAST(e.enteredAt AS DATE)")
    List<Object[]> countDailyParticipants(@Param("campaignId") Long campaignId);
}
