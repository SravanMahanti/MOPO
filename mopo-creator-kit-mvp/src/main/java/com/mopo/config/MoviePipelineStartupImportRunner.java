package com.mopo.config;

import com.mopo.repository.MovieRepository;
import com.mopo.service.MovieDataPipelineService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * Smart movie import runner that:
 * 1. ALWAYS imports when the movie table is empty (fresh DB recovery)
 * 2. Imports on startup when explicitly enabled via config flag
 * 3. Skips if DB already has movies and flag is off
 * 4. ALWAYS imports the full Telugu catalogue the first time it runs
 *    (when no movie with original_language "te" exists yet), then never
 *    again — the Telugu import is a one-time backfill, not a recurring job.
 *
 * This ensures that after a DB rebuild, movies auto-populate from TMDB
 * without any manual intervention — as long as TMDB_API_KEY is set.
 */
@Component
@Order(2000)
public class MoviePipelineStartupImportRunner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(MoviePipelineStartupImportRunner.class);

    private final MovieDataPipelineService pipelineService;
    private final MovieRepository movieRepository;

    @Value("${mopo.movie-pipeline.run-bulk-import-on-startup:false}")
    private boolean forceImportOnStartup;

    public MoviePipelineStartupImportRunner(MovieDataPipelineService pipelineService,
                                             MovieRepository movieRepository) {
        this.pipelineService = pipelineService;
        this.movieRepository = movieRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!pipelineService.isConfigured()) {
            log.warn("Skipping startup movie import: TMDB API key not configured (set TMDB_API_KEY env var)");
            return;
        }

        long movieCount = movieRepository.count();
        // Capture the Telugu count BEFORE the bulk import runs: on a fresh
        // DB the bulk import itself may import a stray Telugu film, which
        // would otherwise make the check below think the Telugu catalogue
        // is already present.
        long teluguCount = movieRepository.countByOriginalLanguage("te");

        if (movieCount == 0) {
            log.info("Movie table is empty — auto-importing from TMDB to populate fresh database…");
            runImport();
        } else if (forceImportOnStartup) {
            log.info("Startup bulk import enabled (DB has {} movies, importing new ones)…", movieCount);
            runImport();
        } else {
            log.info("Skipping startup import: DB already has {} movies. Set MOPO_MOVIE_PIPELINE_RUN_IMPORT_ON_STARTUP=true to force.", movieCount);
        }

        if (teluguCount == 0) {
            log.info("No Telugu movies in the catalogue yet — importing all Telugu films from TMDB…");
            runTeluguImport();
        } else {
            log.info("Telugu catalogue already present ({} Telugu movies) — skipping Telugu import.", teluguCount);
        }
    }

    private void runImport() {
        try {
            int imported = pipelineService.bulkImportMoviesByRegion();
            log.info("Startup bulk import finished — imported {} new movies from TMDB (7 regions × popular/top-rated/now-playing)", imported);
        } catch (Exception e) {
            log.error("Startup bulk import failed: {}", e.getMessage(), e);
        }
    }

    private void runTeluguImport() {
        try {
            int imported = pipelineService.importAllTeluguMovies();
            log.info("Startup Telugu import finished — imported {} new Telugu movies from TMDB", imported);
        } catch (Exception e) {
            log.error("Startup Telugu import failed: {}", e.getMessage(), e);
        }
    }
}
