package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.MoviePerson;

@Repository
public interface MoviePersonRepository extends JpaRepository<MoviePerson, MoviePerson.MoviePersonId> {
    boolean existsByMovieIdAndPersonIdAndRole(Long movieId, Long personId, String role);
    java.util.List<MoviePerson> findByMovieId(Long movieId);
}
