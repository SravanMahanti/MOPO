package com.mopo.repository;

import com.mopo.entity.Promotion;
import com.mopo.entity.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PromotionRepository extends JpaRepository<Promotion, Long> {

    @Query("SELECT COALESCE(SUM(p.viewCount), 0) FROM Promotion p")
    long sumAllViewCounts();

    List<Promotion> findByOwner(User owner);
    List<Promotion> findByOwnerId(Long ownerId);
    Optional<Promotion> findByIdAndOwnerId(Long id, Long ownerId);
    long countByOwnerId(Long ownerId);

    /** Public feed: the newest promotions across all studios. */
    List<Promotion> findTop20ByOrderByIdDesc();

    /** P3 public feed: only published promotions, newest first. */
    List<Promotion> findTop20ByPublishedTrueOrderByIdDesc();

    /** P3: published promotions for one movie, newest first (movie page). */
    List<Promotion> findTop20ByPublishedTrueAndMovieIdOrderByIdDesc(Long movieId);

    /** P3: published promotions of one type, newest first (feed filter). */
    List<Promotion> findTop20ByPublishedTrueAndTypeOrderByIdDesc(com.mopo.entity.PromotionType type);

    @Query("SELECT COALESCE(SUM(p.viewCount), 0) FROM Promotion p WHERE p.owner.id = :ownerId")
    long sumViewCountsByOwnerId(Long ownerId);
}

