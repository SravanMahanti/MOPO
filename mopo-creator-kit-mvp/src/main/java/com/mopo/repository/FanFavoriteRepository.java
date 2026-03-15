package com.mopo.repository;

import com.mopo.entity.FanFavorite;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface FanFavoriteRepository extends JpaRepository<FanFavorite, Long> {

    List<FanFavorite> findByUserIdOrderByFavoritedAtDesc(Long userId);

    Optional<FanFavorite> findByUserIdAndMovieId(Long userId, Long movieId);

    boolean existsByUserIdAndMovieId(Long userId, Long movieId);

    long countByUserId(Long userId);
}
