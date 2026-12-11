package com.mopo.buzz;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * YouTube retention compliance: comment text (and author name) is deleted
 * once retention_expires_at passes (30 days from fetch). Classifications
 * and aggregates live in separate tables and are kept — the purge never
 * cascades. Derived-aggregate long retention remains gated on YouTube
 * derived-metrics amendment acceptance (research risk, tracked outside
 * this code).
 */
@Service
public class RetentionPurgeService {

    private static final Logger log = LoggerFactory.getLogger(RetentionPurgeService.class);

    private final BuzzCommentSampleRepository sampleRepo;

    public RetentionPurgeService(BuzzCommentSampleRepository sampleRepo) {
        this.sampleRepo = sampleRepo;
    }

    @Scheduled(cron = "0 30 3 * * *")
    @Transactional
    public int purgeExpiredScheduled() {
        int purged = purgeExpired(LocalDateTime.now());
        if (purged > 0) log.info("Buzz retention purge: cleared text on {} expired comment samples", purged);
        return purged;
    }

    @Transactional
    public int purgeExpired(LocalDateTime now) {
        List<BuzzCommentSample> expired =
                sampleRepo.findByRetentionExpiresAtBeforeAndTextPurgedFalse(now);
        for (BuzzCommentSample s : expired) {
            s.setTextContent(null);
            s.setAuthorDisplayName(null);
            s.setTextPurged(true);
        }
        sampleRepo.saveAll(expired);
        return expired.size();
    }
}
