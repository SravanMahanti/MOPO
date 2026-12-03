package com.mopo.repository;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.LeakFindingStatus;
import com.mopo.entity.WatchedFilm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface LeakFindingRepository extends JpaRepository<LeakFinding, Long> {

    List<LeakFinding> findByFilmOrderByDetectedAtDesc(WatchedFilm film);

    List<LeakFinding> findByFilmAndStatusOrderByDetectedAtDesc(WatchedFilm film, LeakFindingStatus status);

    /** Dedupe check: a film must not get the same URL recorded twice. */
    boolean existsByFilmAndSourceUrl(WatchedFilm film, String sourceUrl);

    long countByFilmAndStatus(WatchedFilm film, LeakFindingStatus status);
}
