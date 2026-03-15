package com.mopo.repository;

import com.mopo.entity.SubscriptionStatus;
import com.mopo.entity.UserSubscription;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserSubscriptionRepository extends JpaRepository<UserSubscription, Long> {
    Optional<UserSubscription> findByUserIdAndStatusIn(Long userId, java.util.Collection<SubscriptionStatus> statuses);
    Optional<UserSubscription> findTopByUserIdOrderByCreatedAtDesc(Long userId);
    Optional<UserSubscription> findByStripeSubscriptionId(String stripeSubscriptionId);
    Optional<UserSubscription> findByStripeCustomerId(String stripeCustomerId);
}
