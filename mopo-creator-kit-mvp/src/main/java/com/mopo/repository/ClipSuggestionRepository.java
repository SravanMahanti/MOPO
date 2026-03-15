package com.mopo.repository;

import com.mopo.entity.ClipSuggestion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ClipSuggestionRepository extends JpaRepository<ClipSuggestion, Long> {

    List<ClipSuggestion> findBySourceVideoUrlOrderByConfidenceScoreDesc(String sourceVideoUrl);

    List<ClipSuggestion> findByPromotionIdOrderByConfidenceScoreDesc(Long promotionId);
}
