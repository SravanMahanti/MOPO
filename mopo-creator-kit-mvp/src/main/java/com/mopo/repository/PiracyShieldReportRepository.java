package com.mopo.repository;

import com.mopo.entity.PiracyShieldReport;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface PiracyShieldReportRepository extends JpaRepository<PiracyShieldReport, Long> {
    List<PiracyShieldReport> findByMovieIdOrderByCreatedAtDesc(Long movieId);
    List<PiracyShieldReport> findByUserIdOrderByCreatedAtDesc(Long userId);
}
