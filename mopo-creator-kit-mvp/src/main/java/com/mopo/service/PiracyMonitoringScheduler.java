package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(name = "mopo.piracy-monitoring.enabled", havingValue = "true", matchIfMissing = true)
public class PiracyMonitoringScheduler {

    private static final Logger logger = LoggerFactory.getLogger(PiracyMonitoringScheduler.class);

    private final PiracyMonitoringService monitoringService;
    private final TakedownSubmissionService submissionService;

    public PiracyMonitoringScheduler(PiracyMonitoringService monitoringService,
                                     TakedownSubmissionService submissionService) {
        this.monitoringService = monitoringService;
        this.submissionService = submissionService;
    }

    /**
     * Run scheduled piracy monitoring every 6 hours (at minute 0).
     * Cron uses a step on the hour field (see {@code @Scheduled} value).
     */
    @Scheduled(cron = "0 0 */6 * * *")
    public void scheduledPiracyMonitoring() {
        logger.info("Starting scheduled piracy monitoring run");
        try {
            monitoringService.monitorAllProtectedMovies();
            logger.info("Scheduled piracy monitoring completed successfully");
        } catch (Exception e) {
            logger.error("Error during scheduled piracy monitoring: {}", e.getMessage(), e);
        }
    }

    /**
     * Retry failed notices daily at 3 AM.
     * Cron expression: 0 0 3 * * * = every day at 3:00 AM
     */
    @Scheduled(cron = "0 0 3 * * *")
    public void retryFailedNotices() {
        logger.info("Starting retry of failed takedown notices");
        try {
            submissionService.retryFailedNotices();
            logger.info("Failed notice retry completed successfully");
        } catch (Exception e) {
            logger.error("Error during failed notice retry: {}", e.getMessage(), e);
        }
    }
}
