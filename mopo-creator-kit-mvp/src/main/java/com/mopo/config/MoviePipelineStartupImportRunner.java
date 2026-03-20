package com.mopo.config;

import com.mopo.service.MovieDataPipelineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Runs the same bulk TMDB import as {@link com.mopo.service.MovieDataScheduler#scheduledBulkImport()}
 * once at startup when enabled (for local dev / manual runs without waiting for 2 AM cron).
 */
@Component
@Order(2000)
@ConditionalOnProperty(name = "mopo.movie-pipeline.run-bulk-import-on-startup", havingValue = "true")
public class MoviePipelineStartupImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MoviePipelineStartupImportRunner.class);

    private final MovieDataPipelineService pipelineService;

    public MoviePipelineStartupImportRunner(MovieDataPipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!pipelineService.isConfigured()) {
            log.warn("Skipping startup movie import: TMDB API key not configured (tmdb.api-key / TMDB_API_KEY)");
            return;
        }
        log.info("Startup bulk movie import (same job as scheduled 2 AM task)…");
        try {
            int imported = pipelineService.bulkImportMoviesByRegion();
            log.info("Startup bulk import finished. Imported {} new movies from TMDB", imported);
        } catch (Exception e) {
            log.error("Startup bulk import failed: {}", e.getMessage(), e);
        }
    }
}
