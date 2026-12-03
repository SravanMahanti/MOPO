package com.mopo.repository;

import com.mopo.entity.TakedownDeliveryAttempt;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface TakedownDeliveryAttemptRepository extends JpaRepository<TakedownDeliveryAttempt, Long> {

    /** Attempts for a notice, newest first — the first row is the latest attempt. */
    @Query("SELECT a FROM TakedownDeliveryAttempt a WHERE a.notice.id = :noticeId ORDER BY a.attemptedAt DESC, a.id DESC")
    List<TakedownDeliveryAttempt> findByNoticeIdOrderByAttemptedAtDesc(@Param("noticeId") Long noticeId);
}
