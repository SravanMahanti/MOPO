package com.mopo.repository;

import com.mopo.entity.PlatformRate;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface PlatformRateRepository extends JpaRepository<PlatformRate, Long> {
    List<PlatformRate> findByPlatformAndTerritory(String platform, String territory);
    Optional<PlatformRate> findByPlatformAndTerritoryAndGenreAndRateType(
            String platform, String territory, String genre, String rateType);
    List<PlatformRate> findByPlatform(String platform);
}

