package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.MovieVersion;

@Repository
public interface MovieVersionRepository extends JpaRepository<MovieVersion, Long> {
    boolean existsByMovieIdAndVersionTypeAndLanguageCode(Long movieId, String versionType, String languageCode);
    java.util.List<MovieVersion> findByMovieId(Long movieId);
}
