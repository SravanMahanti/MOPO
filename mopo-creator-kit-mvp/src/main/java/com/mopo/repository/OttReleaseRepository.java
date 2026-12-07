package com.mopo.repository;

import com.mopo.entity.OttRelease;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface OttReleaseRepository extends JpaRepository<OttRelease, Long> {

    /** All curated rows, newest first — the service buckets them into weeks. */
    List<OttRelease> findAllByOrderByOttReleaseDateDesc();
}
