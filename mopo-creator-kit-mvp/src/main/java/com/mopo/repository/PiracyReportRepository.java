package com.mopo.repository;

import com.mopo.entity.PiracyReport;
import com.mopo.entity.Movie;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;

@Repository
public interface PiracyReportRepository extends JpaRepository<PiracyReport, Long> {
    
    List<PiracyReport> findByMovie(Movie movie);
    
    List<PiracyReport> findByMovieOrderByDetectedAtDesc(Movie movie);

    Page<PiracyReport> findByMovieOrderByDetectedAtDesc(Movie movie, Pageable pageable);
    
    List<PiracyReport> findByReportBatchId(String reportBatchId);
    
    List<PiracyReport> findByIsActiveTrue();
    
    List<PiracyReport> findByMovieAndIsActiveTrue(Movie movie);
    
    @Query("SELECT COUNT(p) FROM PiracyReport p WHERE p.movie = :movie")
    Long countByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT COUNT(p) FROM PiracyReport p WHERE p.movie = :movie AND p.isActive = true")
    Long countActiveByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT p.contentType, COUNT(p) FROM PiracyReport p WHERE p.movie = :movie GROUP BY p.contentType")
    List<Object[]> countByContentTypeForMovie(@Param("movie") Movie movie);
    
    @Query("SELECT p.riskLevel, COUNT(p) FROM PiracyReport p WHERE p.movie = :movie GROUP BY p.riskLevel")
    List<Object[]> countByRiskLevelForMovie(@Param("movie") Movie movie);
    
    List<PiracyReport> findByDetectedAtAfter(LocalDateTime dateTime);
    
    boolean existsByMovieAndWebsiteUrl(Movie movie, String websiteUrl);
}
