package com.mopo.repository;

import com.mopo.entity.SubscriptionPlan;
import com.mopo.entity.SubscriptionTier;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface SubscriptionPlanRepository extends JpaRepository<SubscriptionPlan, Long> {
    Optional<SubscriptionPlan> findByTier(SubscriptionTier tier);
    List<SubscriptionPlan> findByActiveTrueOrderByMonthlyPriceUsdAsc();
    Optional<SubscriptionPlan> findByStripePriceId(String stripePriceId);
}
