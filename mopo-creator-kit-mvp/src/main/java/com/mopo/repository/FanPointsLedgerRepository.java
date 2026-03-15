package com.mopo.repository;

import com.mopo.entity.FanPointsLedger;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface FanPointsLedgerRepository extends JpaRepository<FanPointsLedger, Long> {

    List<FanPointsLedger> findByUserIdOrderByCreatedAtDesc(Long userId);

    List<FanPointsLedger> findTop20ByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("SELECT COALESCE(SUM(p.points), 0) FROM FanPointsLedger p WHERE p.user.id = :userId")
    Integer sumPointsByUserId(@Param("userId") Long userId);
}
