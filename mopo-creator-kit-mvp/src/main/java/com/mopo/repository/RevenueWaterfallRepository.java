package com.mopo.repository;

import com.mopo.entity.RevenueWaterfall;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RevenueWaterfallRepository extends JpaRepository<RevenueWaterfall, Long> {
    List<RevenueWaterfall> findByMovieIdOrderByCreatedAtDesc(Long movieId);
    List<RevenueWaterfall> findByUserIdOrderByCreatedAtDesc(Long userId);
}
