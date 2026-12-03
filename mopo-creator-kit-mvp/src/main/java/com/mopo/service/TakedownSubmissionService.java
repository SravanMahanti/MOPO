package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.entity.TakedownDeliveryAttempt;
import com.mopo.repository.DmcaTakedownRepository;
import com.mopo.repository.TakedownDeliveryAttemptRepository;
import com.mopo.service.GoogleRemovalService.RemovalResult;
import com.mopo.service.TakedownDeliveryPort.DeliveryResult;
import com.mopo.service.TakedownDeliveryPort.DeliveryStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Submits DMCA takedown notices and Google removal requests — for real, with
 * receipts.
 *
 * <p>Every submission attempt is delegated to a delivery channel
 * ({@link TakedownDeliveryPort} for email, {@link GoogleRemovalService} for
 * Search Console removals) and a {@link TakedownDeliveryAttempt} receipt is
 * persisted for every attempt. The notice's {@code status} is a roll-up of
 * the latest attempt: it becomes {@code SENT} only when the channel accepted
 * the notice, {@code FAILED} when the channel rejected it, and
 * {@code NOT_CONFIGURED} when no channel is available (no mail provider /
 * no Search Console credentials) — logging alone never marks a notice
 * {@code SENT}. {@code retryCount} increments only on real attempts (an
 * actual send was attempted), not on {@code NOT_CONFIGURED} outcomes.</p>
 */
@Service
public class TakedownSubmissionService {

    private static final Logger logger = LoggerFactory.getLogger(TakedownSubmissionService.class);

    private final DmcaTakedownRepository takedownRepository;
    private final TakedownDeliveryAttemptRepository attemptRepository;
    private final TakedownDeliveryPort deliveryPort;
    private final GoogleRemovalService googleRemovalService;

    public TakedownSubmissionService(DmcaTakedownRepository takedownRepository,
                                     TakedownDeliveryAttemptRepository attemptRepository,
                                     TakedownDeliveryPort deliveryPort,
                                     GoogleRemovalService googleRemovalService) {
        this.takedownRepository = takedownRepository;
        this.attemptRepository = attemptRepository;
        this.deliveryPort = deliveryPort;
        this.googleRemovalService = googleRemovalService;
    }

    @Transactional
    public void submitDmcaNotice(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to submit non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();

        if (notice.getHostingProviderEmail() == null || notice.getHostingProviderEmail().isBlank()) {
            recordAttempt(notice, "EMAIL", DeliveryStatus.NOT_CONFIGURED,
                    "No hosting provider email on file — nothing sent");
            rollUpStatus(notice, DeliveryStatus.NOT_CONFIGURED, false);
            takedownRepository.save(notice);
            logger.warn("Notice {} has no hosting provider email; recorded NOT_CONFIGURED", noticeId);
            return;
        }

        logger.info("Submitting DMCA notice {} to {} ({}) for URL: {}",
                noticeId, notice.getHostingProvider(), notice.getHostingProviderEmail(),
                notice.getInfringingUrl());

        DeliveryResult result = deliveryPort.deliver(notice);
        recordAttempt(notice, "EMAIL", result.status(), result.providerResponse());
        boolean realAttempt = result.status() == DeliveryStatus.SENT || result.status() == DeliveryStatus.FAILED;
        rollUpStatus(notice, result.status(), realAttempt);
        takedownRepository.save(notice);

        logger.info("DMCA notice {} delivery outcome: {}", noticeId, result.status());
    }

    @Transactional
    public void submitGoogleRemoval(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to submit Google removal for non-existent notice {}", noticeId);
            return;
        }

        DmcaTakedownNotice notice = opt.get();

        // Real removal requests go through the Google Search Console API /
        // Removals tool — not the Safe Browsing API (see GoogleRemovalService).
        logger.info("Submitting Google removal request for notice {} URL: {}",
                noticeId, notice.getInfringingUrl());

        RemovalResult result = googleRemovalService.submit(notice);
        recordAttempt(notice, "GOOGLE_REMOVAL", result.status(), result.providerResponse());
        if (result.requestId() != null) {
            notice.setGoogleRequestId(result.requestId());
        }
        boolean realAttempt = result.status() == DeliveryStatus.SENT || result.status() == DeliveryStatus.FAILED;
        rollUpStatus(notice, result.status(), realAttempt);
        takedownRepository.save(notice);

        logger.info("Google removal request {} outcome: {}", noticeId, result.status());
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

    /** Delivery receipts for a notice, newest first. */
    public List<TakedownDeliveryAttempt> getDeliveryAttempts(Long noticeId) {
        return attemptRepository.findByNoticeIdOrderByAttemptedAtDesc(noticeId);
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

    private void recordAttempt(DmcaTakedownNotice notice, String channel,
                               DeliveryStatus status, String providerResponse) {
        TakedownDeliveryAttempt attempt = new TakedownDeliveryAttempt(
                notice, channel, status.name(), providerResponse);
        attemptRepository.save(attempt);
    }

    /**
     * Roll the notice status up from the latest attempt outcome. Only a real
     * attempt (the channel was actually invoked) increments the retry count
     * or sets {@code sentAt}.
     */
    private void rollUpStatus(DmcaTakedownNotice notice, DeliveryStatus outcome, boolean realAttempt) {
        notice.setStatus(outcome.name());
        notice.setUpdatedAt(LocalDateTime.now());
        if (realAttempt) {
            notice.setRetryCount(notice.getRetryCount() + 1);
            if (outcome == DeliveryStatus.SENT) {
                notice.setSentAt(LocalDateTime.now());
            }
        }
    }
}
