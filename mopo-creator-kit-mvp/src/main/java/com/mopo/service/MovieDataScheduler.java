package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Scheduled tasks for movie data pipeline.
 * Runs daily bulk import at 2 AM and delta updates at 6 AM.
 * Disable by setting mopo.movie-pipeline.scheduler-enabled=false
 */
@Component
@ConditionalOnProperty(name = "mopo.movie-pipeline.scheduler-enabled", havingValue = "true", matchIfMissing = true)
public class MovieDataScheduler {

    private static final Logger logger = LoggerFactory.getLogger(MovieDataScheduler.class);

    private final MovieDataPipelineService pipelineService;

    @Value("${mopo.movie-pipeline.scheduler-enabled:true}")
    private boolean enabled;

    public MovieDataScheduler(MovieDataPipelineService pipelineService) {
        this.pipelineService = pipelineService;
    }

    /**
     * Daily bulk import at 2:00 AM.
     * Fetches movies across all regions and imports new ones.
     * Cron: 0 0 2 * * * = 2:00 AM every day (Spring 6-field: sec min hour dom mon dow)
     */
    @Scheduled(cron = "0 0 2 * * *")
    public void scheduledBulkImport() {
        if (!enabled) {
            logger.debug("Movie data scheduler is disabled");
            return;
        }

        logger.info("Starting scheduled bulk movie import");
        try {
            int imported = pipelineService.bulkImportMoviesByRegion();
            logger.info("Scheduled bulk import completed successfully. Imported {} new movies", imported);
        } catch (Exception e) {
            logger.error("Scheduled bulk import failed: {}", e.getMessage(), e);
        }
    }

    /**
     * Daily delta update at 6:00 AM.
     * Refreshes data for recently modified movies.
     * Cron: 0 0 6 * * * = 6:00 AM every day
     */
    @Scheduled(cron = "0 0 6 * * *")
    public void scheduledDeltaUpdate() {
        if (!enabled) {
            logger.debug("Movie data scheduler is disabled");
            return;
        }

        logger.info("Starting scheduled delta update of movies");
        try {
            int updated = pipelineService.deltaUpdateMovies();
            logger.info("Scheduled delta update completed successfully. Updated {} movies", updated);
        } catch (Exception e) {
            logger.error("Scheduled delta update failed: {}", e.getMessage(), e);
        }
    }
}
