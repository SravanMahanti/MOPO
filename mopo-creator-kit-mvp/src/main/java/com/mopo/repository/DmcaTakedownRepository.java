package com.mopo.repository;

import com.mopo.entity.DmcaTakedownNotice;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface DmcaTakedownRepository extends JpaRepository<DmcaTakedownNotice, Long> {

    List<DmcaTakedownNotice> findByUserId(Long userId);

    List<DmcaTakedownNotice> findByMovieId(Long movieId);

    long countByMovieId(Long movieId);

    List<DmcaTakedownNotice> findByStatus(String status);

    List<DmcaTakedownNotice> findByUserIdAndMovieId(Long userId, Long movieId);

    long countByUserIdAndStatus(Long userId, String status);

    long countByMovieIdAndStatus(Long movieId, String status);

    List<DmcaTakedownNotice> findByStatusAndSentAtBefore(String status, LocalDateTime before);

    Page<DmcaTakedownNotice> findByUserIdOrderByCreatedAtDesc(Long userId, Pageable pageable);

    @Query("SELECT d FROM DmcaTakedownNotice d WHERE d.userId = :userId ORDER BY d.createdAt DESC LIMIT 10")
    List<DmcaTakedownNotice> findRecentByUserId(@Param("userId") Long userId);

    List<DmcaTakedownNotice> findByStatusAndRetryCountLessThan(String status, int maxRetries);

    long countByUserIdAndStatusIn(Long userId, List<String> statuses);
}
