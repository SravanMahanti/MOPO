package com.mopo.repository;

import com.mopo.entity.RightsClearance;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

/**
 * Repository for RightsClearance entity.
 * Provides methods to query rights clearance analyses by movie or user.
 */
@Repository
public interface RightsClearanceRepository extends JpaRepository<RightsClearance, Long> {

    /**
     * Find all clearance analyses for a specific movie.
     */
    List<RightsClearance> findByMovieId(Long movieId);

    /**
     * Find the most recent clearance analysis for a movie.
     */
    @Query("SELECT rc FROM RightsClearance rc WHERE rc.movieId = :movieId ORDER BY rc.createdAt DESC LIMIT 1")
    Optional<RightsClearance> findMostRecentByMovieId(@Param("movieId") Long movieId);

    /**
     * Find all clearance analyses requested by a specific user.
     */
    List<RightsClearance> findByRequestedBy(Long requestedBy);

    /**
     * Find all completed clearance analyses for a user, ordered by most recent.
     */
    @Query("SELECT rc FROM RightsClearance rc WHERE rc.requestedBy = :requestedBy AND rc.status = 'COMPLETED' ORDER BY rc.completedAt DESC")
    List<RightsClearance> findCompletedByRequestedBy(@Param("requestedBy") Long requestedBy);

    /**
     * Find pending or analyzing analyses.
     */
    @Query("SELECT rc FROM RightsClearance rc WHERE rc.status IN ('PENDING', 'ANALYZING') ORDER BY rc.createdAt ASC")
    List<RightsClearance> findInProgress();
}
