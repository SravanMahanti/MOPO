package com.mopo.repository;

import com.mopo.entity.MovieListLike;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MovieListLikeRepository extends JpaRepository<MovieListLike, Long> {

    boolean existsByListIdAndUserId(Long listId, Long userId);

    long countByListId(Long listId);

    Optional<MovieListLike> findByListIdAndUserId(Long listId, Long userId);

    @Query("DELETE FROM MovieListLike mll WHERE mll.listId = :listId AND mll.userId = :userId")
    void deleteByListIdAndUserId(@Param("listId") Long listId, @Param("userId") Long userId);
}
