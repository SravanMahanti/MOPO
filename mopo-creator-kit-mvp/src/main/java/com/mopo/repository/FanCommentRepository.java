package com.mopo.repository;

import com.mopo.entity.FanComment;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanCommentRepository extends JpaRepository<FanComment, Long> {

    List<FanComment> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<FanComment> findByPromotionIdOrderByCreatedAtDesc(Long promotionId);

    List<FanComment> findByUserIdOrderByCreatedAtDesc(Long userId);

    long countByMovieId(Long movieId);

    long countByPromotionId(Long promotionId);

    @Query("SELECT c FROM FanComment c WHERE c.user.id IN :userIds ORDER BY c.createdAt DESC")
    List<FanComment> findByUserIdInOrderByCreatedAtDesc(@Param("userIds") List<Long> userIds);
}
