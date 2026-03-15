package com.mopo.repository;

import com.mopo.entity.MovieReview;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MovieReviewRepository extends JpaRepository<MovieReview, Long> {

    List<MovieReview> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<MovieReview> findByUserIdOrderByCreatedAtDesc(Long userId);

    Optional<MovieReview> findByUserIdAndMovieId(Long userId, Long movieId);

    boolean existsByUserIdAndMovieId(Long userId, Long movieId);

    long countByMovieId(Long movieId);

    @Query("SELECT AVG(r.rating) FROM MovieReview r WHERE r.movie.id = :movieId")
    Double findAverageRatingByMovieId(@Param("movieId") Long movieId);

    @Query("SELECT r FROM MovieReview r WHERE r.user.id IN :userIds ORDER BY r.createdAt DESC")
    List<MovieReview> findByUserIdInOrderByCreatedAtDesc(@Param("userIds") List<Long> userIds);
}
