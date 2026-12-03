package com.mopo.repository;

import com.mopo.entity.AiUsageRecord;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface AiUsageRecordRepository extends JpaRepository<AiUsageRecord, Long> {

    /** All usage rows for a user since the given instant (monthly window). */
    List<AiUsageRecord> findByUserAndCreatedAtAfter(User user, LocalDateTime since);
}
