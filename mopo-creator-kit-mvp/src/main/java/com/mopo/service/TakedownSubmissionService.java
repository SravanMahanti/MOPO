package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.repository.DmcaTakedownRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Service
public class TakedownSubmissionService {

    private static final Logger logger = LoggerFactory.getLogger(TakedownSubmissionService.class);

    private final DmcaTakedownRepository takedownRepository;

    public TakedownSubmissionService(DmcaTakedownRepository takedownRepository) {
        this.takedownRepository = takedownRepository;
    }

    @Transactional
    public void submitDmcaNotice(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to submit non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();

        // In production, this would send an email to the hosting provider's abuse address
        logger.info("Submitting DMCA notice {} to {} for URL: {}",
            noticeId, notice.getHostingProvider(), notice.getInfringingUrl());

        notice.setStatus("SENT");
        notice.setSentAt(LocalDateTime.now());
        notice.setRetryCount(notice.getRetryCount() + 1);
        takedownRepository.save(notice);

        logger.info("DMCA notice {} marked as SENT", noticeId);
    }

    @Transactional
    public void submitGoogleRemoval(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to submit Google removal for non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();

        // In production, this would call the Google Safe Browsing API
        logger.info("Submitting Google removal request for notice {} URL: {}",
            noticeId, notice.getInfringingUrl());

        notice.setStatus("SENT");
        notice.setSentAt(LocalDateTime.now());
        notice.setRetryCount(notice.getRetryCount() + 1);
        takedownRepository.save(notice);

        logger.info("Google removal request {} marked as SENT", noticeId);
    }

    @Transactional
    public void submitBulkNotices(List<Long> noticeIds) {
        logger.info("Submitting bulk {} takedown notices", noticeIds.size());

        for (Long noticeId : noticeIds) {
            try {
                submitDmcaNotice(noticeId);
            } catch (Exception e) {
                logger.error("Failed to submit notice {}: {}", noticeId, e.getMessage());
            }
        }

        logger.info("Bulk submission complete");
    }

    public Optional<DmcaTakedownNotice> checkNoticeStatus(Long noticeId) {
        Optional<DmcaTakedownNotice> notice = takedownRepository.findById(noticeId);

        if (notice.isPresent()) {
            DmcaTakedownNotice n = notice.get();
            logger.info("Notice {} status: {} (removed at: {})",
                noticeId, n.getStatus(), n.getRemovedAt());
        }

        return notice;
    }

    @Transactional
    public void retryFailedNotices() {
        List<DmcaTakedownNotice> failedNotices = takedownRepository
            .findByStatusAndRetryCountLessThan("FAILED", 3);

        logger.info("Found {} failed notices to retry", failedNotices.size());

        for (DmcaTakedownNotice notice : failedNotices) {
            try {
                submitDmcaNotice(notice.getId());
                logger.info("Retried notice {}", notice.getId());
            } catch (Exception e) {
                logger.error("Failed to retry notice {}: {}", notice.getId(), e.getMessage());
            }
        }
    }

    @Transactional
    public void escalateToLegal(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to escalate non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();
        notice.setStatus("ESCALATED");
        notice.setUpdatedAt(LocalDateTime.now());
        takedownRepository.save(notice);

        logger.info("Notice {} escalated to legal team", noticeId);
    }

    @Transactional
    public void markAsRemoved(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to mark non-existent notice as removed {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();
        notice.setStatus("REMOVED");
        notice.setRemovedAt(LocalDateTime.now());
        notice.setUpdatedAt(LocalDateTime.now());
        takedownRepository.save(notice);

        logger.info("Notice {} marked as REMOVED", noticeId);
    }

    @Transactional
    public void handleCounterNotice(Long noticeId, String counterNoticeText) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to handle counter notice for non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();
        notice.setStatus("COUNTER_NOTICED");
        notice.setResponseText(counterNoticeText);
        notice.setUpdatedAt(LocalDateTime.now());
        takedownRepository.save(notice);

        logger.info("Notice {} received counter-notice", noticeId);
        logger.warn("Counter-notice received for notice {} - legal review required", noticeId);
    }
}
