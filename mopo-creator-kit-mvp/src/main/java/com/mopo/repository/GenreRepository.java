package com.mopo.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import com.mopo.entity.Genre;

@Repository
public interface GenreRepository extends JpaRepository<Genre, Long> {
    java.util.Optional<Genre> findFirstByNameIgnoreCase(String name);
}
