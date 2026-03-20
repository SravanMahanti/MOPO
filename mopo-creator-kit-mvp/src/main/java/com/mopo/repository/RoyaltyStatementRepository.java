package com.mopo.repository;

import com.mopo.entity.RoyaltyStatement;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface RoyaltyStatementRepository extends JpaRepository<RoyaltyStatement, Long> {
    List<RoyaltyStatement> findByUser(User user);
    List<RoyaltyStatement> findByUserOrderByCreatedAtDesc(User user);
    List<RoyaltyStatement> findByStatus(String status);
    List<RoyaltyStatement> findByPlatform(String platform);
}

