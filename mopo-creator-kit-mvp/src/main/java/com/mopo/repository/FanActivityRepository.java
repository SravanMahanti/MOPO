package com.mopo.repository;

import com.mopo.entity.FanActivity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanActivityRepository extends JpaRepository<FanActivity, Long> {

    List<FanActivity> findByUserIdOrderByActivityAtDesc(Long userId);

    @Query("SELECT fa FROM FanActivity fa WHERE fa.user.id = :userId AND fa.activityType = :type ORDER BY fa.activityAt DESC")
    List<FanActivity> findByUserIdAndType(@Param("userId") Long userId, @Param("type") String type);

    @Query("SELECT DISTINCT fa.movie.id FROM FanActivity fa WHERE fa.user.id = :userId AND fa.movie IS NOT NULL")
    List<Long> findDistinctMovieIdsByUserId(@Param("userId") Long userId);

    @Query("SELECT fa FROM FanActivity fa WHERE fa.user.id IN :userIds ORDER BY fa.activityAt DESC")
    List<FanActivity> findByUserIdInOrderByActivityAtDesc(@Param("userIds") List<Long> userIds);

    @Query("SELECT COUNT(fa) FROM FanActivity fa WHERE fa.promotion IS NOT NULL AND fa.activityType <> 'VIEW_PROMOTION'")
    long countPromotionEngagements();
}
