package com.mopo.repository;

import com.mopo.entity.MovieFieldSource;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MovieFieldSourceRepository extends JpaRepository<MovieFieldSource, Long> {

    boolean existsByMovieIdAndFieldNameAndSource(Long movieId, String fieldName, String source);

    List<MovieFieldSource> findByMovieId(Long movieId);
}
