package com.mopo.repository;

import com.mopo.entity.MovieBoxOffice;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface MovieBoxOfficeRepository extends JpaRepository<MovieBoxOffice, Long> {

    Optional<MovieBoxOffice> findByMovieId(Long movieId);
}
