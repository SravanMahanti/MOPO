package com.mopo.repository;

import com.mopo.entity.WatchLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface WatchLogRepository extends JpaRepository<WatchLog, Long> {

    List<WatchLog> findByUserId(Long userId);

    List<WatchLog> findByUserIdOrderByWatchedAtDesc(Long userId);

    long countByUserId(Long userId);

    @Query("SELECT COALESCE(SUM(wl.runtimeMinutes), 0) FROM WatchLog wl WHERE wl.userId = :userId")
    long sumRuntimeByUserId(@Param("userId") Long userId);

    @Query("SELECT wl FROM WatchLog wl WHERE wl.userId = :userId AND wl.watchedAt >= :since ORDER BY wl.watchedAt DESC")
    List<WatchLog> findByUserIdSince(@Param("userId") Long userId, @Param("since") LocalDateTime since);

    @Query("SELECT wl FROM WatchLog wl WHERE wl.userId = :userId ORDER BY wl.watchedAt DESC")
    List<WatchLog> findAllByUserIdOrderByWatchedAtDesc(@Param("userId") Long userId);
}
