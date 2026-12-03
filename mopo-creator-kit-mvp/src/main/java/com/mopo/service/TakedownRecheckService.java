package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.repository.DmcaTakedownRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.HttpStatusCodeException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestTemplate;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Re-checks whether an infringing URL is actually gone after a takedown
 * notice was sent. Issues an HTTP {@code HEAD} (falling back to {@code GET}
 * with no body read when HEAD is rejected) against the infringing URL using
 * the timeout-configured {@link RestTemplate}. A 404/410 marks the notice
 * {@code REMOVED}; anything else leaves the status unchanged and records the
 * observed status code on the notice.
 */
@Service
public class TakedownRecheckService {

    private static final Logger logger = LoggerFactory.getLogger(TakedownRecheckService.class);

    /** Notices sent more than this long ago are re-checked by the daily sweep. */
    static final int RECHECK_AFTER_DAYS = 7;

    private final DmcaTakedownRepository takedownRepository;
    private final RestTemplate restTemplate;

    public TakedownRecheckService(DmcaTakedownRepository takedownRepository, RestTemplate restTemplate) {
        this.takedownRepository = takedownRepository;
        this.restTemplate = restTemplate;
    }

    /**
     * Re-check one notice. Returns the updated notice, or empty if it does not exist.
     * The observed HTTP status code and timestamp are always recorded; only a
     * 404/410 changes the notice status (to {@code REMOVED}).
     */
    @Transactional
    public Optional<DmcaTakedownNotice> recheckNotice(Long noticeId) {
        Optional<DmcaTakedownNotice> opt = takedownRepository.findById(noticeId);
        if (opt.isEmpty()) {
            logger.warn("Attempted to re-check non-existent notice {}", noticeId);
            return Optional.empty();
        }

        DmcaTakedownNotice notice = opt.get();
        Integer statusCode = probe(notice.getInfringingUrl());
        notice.setLastRecheckStatusCode(statusCode);
        notice.setLastRecheckedAt(LocalDateTime.now());
        notice.setUpdatedAt(LocalDateTime.now());

        if (statusCode != null && (statusCode == 404 || statusCode == 410)) {
            notice.setStatus("REMOVED");
            notice.setRemovedAt(LocalDateTime.now());
            logger.info("Notice {} re-check: URL returned {} — marked REMOVED", noticeId, statusCode);
        } else {
            logger.info("Notice {} re-check: URL returned {} — status unchanged ({})",
                    noticeId, statusCode, notice.getStatus());
        }

        return Optional.of(takedownRepository.save(notice));
    }

    /**
     * Daily sweep (4 AM): re-check notices marked SENT more than
     * {@link #RECHECK_AFTER_DAYS} days ago.
     */
    @Scheduled(cron = "0 0 4 * * *")
    public void recheckStaleNotices() {
        List<DmcaTakedownNotice> stale = takedownRepository.findByStatusAndSentAtBefore(
                "SENT", LocalDateTime.now().minusDays(RECHECK_AFTER_DAYS));
        logger.info("Re-checking {} stale SENT notices", stale.size());
        for (DmcaTakedownNotice notice : stale) {
            try {
                recheckNotice(notice.getId());
            } catch (Exception e) {
                logger.error("Failed to re-check notice {}: {}", notice.getId(), e.getMessage());
            }
        }
    }

    /**
     * Probe a URL: HEAD first, GET (response discarded, body never read) when
     * HEAD is rejected (405/501). Returns the observed status code, or null
     * when the URL could not be reached at all.
     */
    Integer probe(String url) {
        try {
            return exchange(url, HttpMethod.HEAD);
        } catch (HttpStatusCodeException e) {
            int code = e.getStatusCode().value();
            if (code == 405 || code == 501) {
                logger.debug("HEAD rejected with {} for {}; falling back to GET", code, url);
                return probeWithGet(url);
            }
            return code;
        } catch (ResourceAccessException e) {
            logger.debug("Could not reach {} for re-check: {}", url, e.getMessage());
            return null;
        }
    }

    private Integer probeWithGet(String url) {
        try {
            return exchange(url, HttpMethod.GET);
        } catch (HttpStatusCodeException e) {
            return e.getStatusCode().value();
        } catch (ResourceAccessException e) {
            logger.debug("Could not reach {} for re-check (GET fallback): {}", url, e.getMessage());
            return null;
        }
    }

    private Integer exchange(String url, HttpMethod method) {
        ResponseEntity<Void> response = restTemplate.exchange(url, method, null, Void.class);
        return response.getStatusCode().value();
    }
}
