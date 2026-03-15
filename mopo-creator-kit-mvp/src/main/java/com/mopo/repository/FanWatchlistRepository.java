package com.mopo.repository;

import com.mopo.entity.FanWatchlist;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FanWatchlistRepository extends JpaRepository<FanWatchlist, Long> {

    List<FanWatchlist> findByUserIdOrderByAddedAtDesc(Long userId);

    Optional<FanWatchlist> findByUserIdAndMovieId(Long userId, Long movieId);

    boolean existsByUserIdAndMovieId(Long userId, Long movieId);

    long countByUserId(Long userId);
}
