package com.mopo.repository;

import com.mopo.entity.CampaignEntry;
import com.mopo.entity.EntryActionType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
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

    @Query("SELECT CAST(e.enteredAt AS DATE), COALESCE(SUM(e.entriesEarned), 0) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "GROUP BY CAST(e.enteredAt AS DATE) ORDER BY CAST(e.enteredAt AS DATE)")
    List<Object[]> countDailyEntries(@Param("campaignId") Long campaignId);

    @Query("SELECT CAST(e.enteredAt AS DATE), COUNT(e), COALESCE(SUM(e.entriesEarned), 0) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "GROUP BY CAST(e.enteredAt AS DATE) ORDER BY CAST(e.enteredAt AS DATE)")
    List<Object[]> countDailyEntriesAndSum(@Param("campaignId") Long campaignId);

    @Query("SELECT EXTRACT(HOUR FROM e.enteredAt), COUNT(e) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "GROUP BY EXTRACT(HOUR FROM e.enteredAt) ORDER BY EXTRACT(HOUR FROM e.enteredAt)")
    List<Object[]> countHourlyEntries(@Param("campaignId") Long campaignId);

    @Query("SELECT e.actionType, COALESCE(SUM(e.entriesEarned), 0) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId GROUP BY e.actionType")
    List<Object[]> sumEntriesByActionType(@Param("campaignId") Long campaignId);

    @Query("SELECT e.actionType, COUNT(e), COALESCE(SUM(e.entriesEarned), 0) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId GROUP BY e.actionType")
    List<Object[]> countAndSumEntriesByActionType(@Param("campaignId") Long campaignId);

    @Query("SELECT COUNT(DISTINCT e.user.id) FROM CampaignEntry e " +
           "WHERE e.campaign.id = :campaignId AND e.actionType IN :actionTypes")
    long countDistinctUsersByActionTypes(@Param("campaignId") Long campaignId,
                                         @Param("actionTypes") List<EntryActionType> actionTypes);

    @Query("SELECT u.city, COUNT(DISTINCT e.user.id) " +
           "FROM CampaignEntry e JOIN e.user u " +
           "WHERE e.campaign.id = :campaignId AND u.city IS NOT NULL " +
           "GROUP BY u.city ORDER BY COUNT(DISTINCT e.user.id) DESC")
    List<Object[]> countParticipantsByCity(@Param("campaignId") Long campaignId);

    @Query("SELECT u.gender, COUNT(DISTINCT e.user.id) " +
           "FROM CampaignEntry e JOIN e.user u " +
           "WHERE e.campaign.id = :campaignId AND u.gender IS NOT NULL " +
           "GROUP BY u.gender")
    List<Object[]> countParticipantsByGender(@Param("campaignId") Long campaignId);

    @Query("SELECT u.state, COUNT(DISTINCT e.user.id) " +
           "FROM CampaignEntry e JOIN e.user u " +
           "WHERE e.campaign.id = :campaignId AND u.state IS NOT NULL " +
           "GROUP BY u.state ORDER BY COUNT(DISTINCT e.user.id) DESC")
    List<Object[]> countParticipantsByState(@Param("campaignId") Long campaignId);

    @Query("SELECT e.user.id FROM CampaignEntry e " +
           "WHERE e.campaign.id = :campaignId " +
           "GROUP BY e.user.id")
    List<Long> findParticipantUserIds(@Param("campaignId") Long campaignId);

    @Query("SELECT COUNT(DISTINCT e2.user.id) FROM CampaignEntry e2 " +
           "WHERE e2.campaign.id = :otherCampaignId AND e2.user.id IN " +
           "(SELECT DISTINCT e.user.id FROM CampaignEntry e WHERE e.campaign.id = :campaignId)")
    long countOverlappingParticipants(@Param("campaignId") Long campaignId,
                                      @Param("otherCampaignId") Long otherCampaignId);

    List<CampaignEntry> findByCampaignIdOrderByEnteredAtDesc(Long campaignId);

    @Query("SELECT e.actionType, COUNT(DISTINCT e.user.id) " +
           "FROM CampaignEntry e WHERE e.campaign.id = :campaignId GROUP BY e.actionType")
    List<Object[]> countDistinctUsersByActionType(@Param("campaignId") Long campaignId);

    boolean existsByCampaignIdAndUserIdAndActionType(Long campaignId, Long userId, EntryActionType actionType);

    boolean existsByCampaignIdAndUserIdAndActionTypeAndEntryDate(
            Long campaignId, Long userId, EntryActionType actionType, LocalDate entryDate);

    @Query("SELECT COUNT(e) FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "AND e.user.id = :userId AND e.actionType = com.mopo.entity.EntryActionType.DAILY_CHECK_IN")
    long countDailyCheckIns(@Param("campaignId") Long campaignId, @Param("userId") Long userId);

    boolean existsByCampaignIdAndUserIdAndActionTypeAndReferredUserId(
            Long campaignId, Long userId, EntryActionType actionType, Long referredUserId);

    @Query("SELECT COUNT(e) FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "AND e.user.id = :userId AND e.actionType = com.mopo.entity.EntryActionType.REFER_FRIEND")
    long countReferrals(@Param("campaignId") Long campaignId, @Param("userId") Long userId);

    @Query("SELECT e FROM CampaignEntry e WHERE e.referralCode = :referralCode")
    List<CampaignEntry> findByReferralCode(@Param("referralCode") String referralCode);

    @Query("SELECT COUNT(e) FROM CampaignEntry e WHERE e.campaign.id = :campaignId " +
           "AND e.user.id = :userId AND e.actionType = com.mopo.entity.EntryActionType.SUBMIT_FAN_ART")
    long countFanArtSubmissions(@Param("campaignId") Long campaignId, @Param("userId") Long userId);

    List<CampaignEntry> findByCampaignIdAndActionType(Long campaignId, EntryActionType actionType);

    @Query(value = "SELECT CASE " +
           "WHEN EXTRACT(YEAR FROM AGE(u.date_of_birth)) < 18 THEN 'Under 18' " +
           "WHEN EXTRACT(YEAR FROM AGE(u.date_of_birth)) BETWEEN 18 AND 24 THEN '18-24' " +
           "WHEN EXTRACT(YEAR FROM AGE(u.date_of_birth)) BETWEEN 25 AND 34 THEN '25-34' " +
           "WHEN EXTRACT(YEAR FROM AGE(u.date_of_birth)) BETWEEN 35 AND 44 THEN '35-44' " +
           "ELSE '45+' END as age_group, COUNT(DISTINCT e.user_id) " +
           "FROM campaign_entry e JOIN users u ON e.user_id = u.id " +
           "WHERE e.campaign_id = :campaignId AND u.date_of_birth IS NOT NULL " +
           "GROUP BY age_group ORDER BY age_group", nativeQuery = true)
    List<Object[]> countParticipantsByAgeGroup(@Param("campaignId") Long campaignId);

    @Query(value = "SELECT u.fan_level, COUNT(DISTINCT e.user_id) " +
           "FROM campaign_entry e JOIN users u ON e.user_id = u.id " +
           "WHERE e.campaign_id = :campaignId AND u.fan_level IS NOT NULL " +
           "GROUP BY u.fan_level ORDER BY COUNT(DISTINCT e.user_id) DESC", nativeQuery = true)
    List<Object[]> countParticipantsByFanLevel(@Param("campaignId") Long campaignId);

    @Query("SELECT COUNT(e) FROM CampaignEntry e " +
           "WHERE e.campaign.id = :campaignId AND CAST(e.enteredAt AS DATE) = CURRENT_DATE")
    long countEntriesToday(@Param("campaignId") Long campaignId);

    @Query(value = "SELECT COUNT(*) FROM campaign_entry " +
           "WHERE campaign_id = :campaignId AND DATE(entered_at) = CURRENT_DATE - INTERVAL '1 day'",
           nativeQuery = true)
    long countEntriesYesterday(@Param("campaignId") Long campaignId);
}
