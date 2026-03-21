package com.mopo.repository;

import com.mopo.entity.MovieList;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MovieListRepository extends JpaRepository<MovieList, Long> {

    List<MovieList> findByUserId(Long userId);

    List<MovieList> findByUserIdOrderByCreatedAtDesc(Long userId);

    @Query("SELECT ml FROM MovieList ml WHERE ml.isPublic = true ORDER BY ml.likeCount DESC")
    List<MovieList> findPublicOrderByLikeCountDesc();

    @Query("SELECT ml FROM MovieList ml WHERE ml.isPublic = true AND LOWER(ml.title) LIKE LOWER(CONCAT('%', :searchTerm, '%')) ORDER BY ml.likeCount DESC")
    List<MovieList> searchByTitleContaining(@Param("searchTerm") String searchTerm);

    @Query("SELECT ml FROM MovieList ml WHERE ml.isPublic = true ORDER BY ml.likeCount DESC LIMIT :limit")
    List<MovieList> findTrendingLists(@Param("limit") int limit);

    Optional<MovieList> findByIdAndUserId(Long id, Long userId);
}
