package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.MovieExternalId;

@Repository
public interface MovieExternalIdRepository extends JpaRepository<MovieExternalId, Long> {
    boolean existsBySourceAndExternalId(String source, String externalId);
    java.util.List<MovieExternalId> findByMovieId(Long movieId);
}
