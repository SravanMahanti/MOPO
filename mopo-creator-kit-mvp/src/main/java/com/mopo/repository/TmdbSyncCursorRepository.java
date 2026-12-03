package com.mopo.repository;

import com.mopo.entity.TmdbSyncCursor;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface TmdbSyncCursorRepository extends JpaRepository<TmdbSyncCursor, Long> {
}
