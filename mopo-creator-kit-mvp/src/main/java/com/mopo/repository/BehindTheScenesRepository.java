package com.mopo.repository;

import com.mopo.entity.BehindTheScenes;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BehindTheScenesRepository extends JpaRepository<BehindTheScenes, Long> {

    List<BehindTheScenes> findByOrderByCreatedAtDesc();

    List<BehindTheScenes> findByMovieIdOrderByCreatedAtDesc(Long movieId);

    List<BehindTheScenes> findByContentTypeOrderByCreatedAtDesc(String contentType);

    List<BehindTheScenes> findByIsExclusiveTrueOrderByCreatedAtDesc();
}
