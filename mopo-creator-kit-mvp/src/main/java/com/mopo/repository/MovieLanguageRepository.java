package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.MovieLanguage;

@Repository
public interface MovieLanguageRepository extends JpaRepository<MovieLanguage, MovieLanguage.MovieLanguageId> {
    boolean existsByMovieIdAndLanguageCodeAndRole(Long movieId, String languageCode, String role);
    java.util.List<MovieLanguage> findByMovieId(Long movieId);
}
