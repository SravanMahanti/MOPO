package com.mopo.repository;

import com.mopo.entity.User;
import com.mopo.entity.WatchedFilm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface WatchedFilmRepository extends JpaRepository<WatchedFilm, Long> {

    List<WatchedFilm> findByOwnerOrderByCreatedAtDesc(User owner);

    Optional<WatchedFilm> findByIdAndOwner(Long id, User owner);

    boolean existsByOwnerAndTitleIgnoreCase(User owner, String title);
}
