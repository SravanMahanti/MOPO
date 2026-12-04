package com.mopo.repository;

import com.mopo.entity.QuizQuestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface QuizQuestionRepository extends JpaRepository<QuizQuestion, Long> {

    List<QuizQuestion> findByCampaignIdOrderByIdAsc(Long campaignId);

    long countByCampaignId(Long campaignId);
}
