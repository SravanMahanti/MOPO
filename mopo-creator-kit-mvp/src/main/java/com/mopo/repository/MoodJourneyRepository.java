package com.mopo.repository;

import com.mopo.entity.MoodJourney;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MoodJourneyRepository extends JpaRepository<MoodJourney, Long> {

    List<MoodJourney> findByUserIdOrderByCreatedAtDesc(Long userId);
}
