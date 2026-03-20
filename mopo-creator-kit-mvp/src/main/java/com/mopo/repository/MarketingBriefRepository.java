package com.mopo.repository;

import com.mopo.entity.MarketingBrief;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MarketingBriefRepository extends JpaRepository<MarketingBrief, Long> {

    List<MarketingBrief> findByMovieId(Long movieId);

    List<MarketingBrief> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<MarketingBrief> findByUserId(Long userId);

    List<MarketingBrief> findByUserIdOrderByCreatedAtDesc(Long userId);
}
