package com.mopo.repository;

import com.mopo.entity.DmcaAuthorization;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface DmcaAuthorizationRepository extends JpaRepository<DmcaAuthorization, Long> {

    List<DmcaAuthorization> findByUserId(Long userId);

    List<DmcaAuthorization> findByMovieId(Long movieId);

    List<DmcaAuthorization> findByUserIdAndMovieId(Long userId, Long movieId);

    List<DmcaAuthorization> findByUserIdAndIsActiveTrue(Long userId);

    boolean existsByUserIdAndMovieIdAndIsActiveTrue(Long userId, Long movieId);

    @Query("SELECT a FROM DmcaAuthorization a WHERE a.userId = :userId AND a.movieId IS NULL AND a.isActive = true")
    List<DmcaAuthorization> findBlankAuthorizationsByUser(@Param("userId") Long userId);

    @Query("SELECT CASE WHEN COUNT(a) > 0 THEN true ELSE false END FROM DmcaAuthorization a WHERE a.userId = :userId AND a.isActive = true AND (a.movieId = :movieId OR a.movieId IS NULL)")
    boolean isUserAuthorizedForMovie(@Param("userId") Long userId, @Param("movieId") Long movieId);

    long countByUserIdAndIsActiveTrue(Long userId);
}
