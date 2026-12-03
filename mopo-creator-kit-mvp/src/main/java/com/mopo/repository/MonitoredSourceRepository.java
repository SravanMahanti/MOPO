package com.mopo.repository;

import com.mopo.entity.MonitoredSource;
import com.mopo.entity.WatchedFilm;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface MonitoredSourceRepository extends JpaRepository<MonitoredSource, Long> {

    List<MonitoredSource> findByFilmOrderByCreatedAtAsc(WatchedFilm film);

    List<MonitoredSource> findByFilmAndEnabledTrue(WatchedFilm film);

    boolean existsByFilmAndSourceTypeAndIdentifier(WatchedFilm film,
                                                   MonitoredSource.SourceType sourceType,
                                                   String identifier);
}
