package com.mopo.repository;

import com.mopo.entity.QuizAnswer;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuizAnswerRepository extends JpaRepository<QuizAnswer, Long> {

    boolean existsByCampaignIdAndQuestionIdAndUserId(Long campaignId, Long questionId, Long userId);

    List<QuizAnswer> findByCampaignIdAndUserId(Long campaignId, Long userId);

    long countByCampaignIdAndUserId(Long campaignId, Long userId);

    @Query("SELECT COUNT(a) FROM QuizAnswer a WHERE a.campaign.id = :campaignId " +
            "AND a.user.id = :userId AND a.correct = true")
    long countCorrectByCampaignIdAndUserId(@Param("campaignId") Long campaignId,
                                           @Param("userId") Long userId);

    @Query("SELECT COALESCE(SUM(a.pointsEarned), 0) FROM QuizAnswer a " +
            "WHERE a.campaign.id = :campaignId AND a.user.id = :userId")
    long sumPointsByCampaignAndUser(@Param("campaignId") Long campaignId,
                                    @Param("userId") Long userId);

    @Query("SELECT DISTINCT a.user.id FROM QuizAnswer a WHERE a.campaign.id = :campaignId")
    List<Long> findDistinctUserIdsByCampaignId(@Param("campaignId") Long campaignId);
}
