package com.mopo.repository;

import com.mopo.entity.FilmMetadata;
import com.mopo.entity.ValuationResult;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;

@Repository
public interface ValuationResultRepository extends JpaRepository<ValuationResult, Long> {
    List<ValuationResult> findByFilmMetadata(FilmMetadata filmMetadata);
    List<ValuationResult> findByFilmMetadataAndPlatform(FilmMetadata filmMetadata, String platform);
    List<ValuationResult> findByFilmMetadataAndValuationType(FilmMetadata filmMetadata, String valuationType);
}

