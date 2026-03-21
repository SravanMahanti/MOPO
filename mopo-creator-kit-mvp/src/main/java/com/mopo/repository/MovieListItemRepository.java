package com.mopo.repository;

import com.mopo.entity.MovieListItem;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface MovieListItemRepository extends JpaRepository<MovieListItem, Long> {

    @Query("SELECT mli FROM MovieListItem mli WHERE mli.listId = :listId ORDER BY mli.position ASC")
    List<MovieListItem> findByListIdOrderByPosition(@Param("listId") Long listId);

    List<MovieListItem> findByListId(Long listId);

    Optional<MovieListItem> findByListIdAndMovieId(Long listId, Long movieId);

    long countByListId(Long listId);
}
