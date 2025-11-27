package com.mopo.repository;

import com.mopo.entity.Supercut;
import com.mopo.entity.SupercutStatus;
import com.mopo.entity.Promotion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface SupercutRepository extends JpaRepository<Supercut, Long> {
    List<Supercut> findByPromotion(Promotion promotion);
    List<Supercut> findByStatus(SupercutStatus status);
    List<Supercut> findByPromotionIdOrderByCreatedAtDesc(Long promotionId);
}
