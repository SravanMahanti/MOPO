package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.service.TakedownDeliveryPort.DeliveryStatus;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.Optional;

/**
 * Credential-gated Google removal step.
 *
 * <p>Without a {@link GoogleRemovalClient} bean (i.e. without Search Console
 * API credentials) this returns {@code NOT_CONFIGURED} — "Google Search
 * Console API credentials not configured — request queued, nothing
 * submitted" — and never marks a notice {@code SENT}. With a client it calls
 * the Search Console removals API and returns the request id. This service
 * does no persistence itself; {@link TakedownSubmissionService} records the
 * attempt receipt and rolls the notice status up from the result.</p>
 *
 * <p>Note: real URL removal goes through the Google Search Console API /
 * Removals tool — not the Safe Browsing API, which the old code comment
 * wrongly named.</p>
 */
@Service
public class GoogleRemovalService {

    private static final Logger logger = LoggerFactory.getLogger(GoogleRemovalService.class);

    static final String NOT_CONFIGURED_MESSAGE =
            "Google Search Console API credentials not configured — request queued, nothing submitted";

    /** Outcome of one Google removal attempt, including the Search Console request id when accepted. */
    public record RemovalResult(DeliveryStatus status, String providerResponse, String requestId) {
    }

    private final Optional<GoogleRemovalClient> removalClient;

    public GoogleRemovalService(Optional<GoogleRemovalClient> removalClient) {
        this.removalClient = removalClient;
    }

    /** Submit (or queue) a Google removal request for {@code notice}. */
    public RemovalResult submit(DmcaTakedownNotice notice) {
        if (removalClient.isEmpty()) {
            logger.warn("Google removal NOT_CONFIGURED for notice {}: {}", notice.getId(), NOT_CONFIGURED_MESSAGE);
            return new RemovalResult(DeliveryStatus.NOT_CONFIGURED, NOT_CONFIGURED_MESSAGE, null);
        }
        try {
            String requestId = removalClient.get().submitRemoval(notice.getInfringingUrl());
            logger.info("Google removal request submitted for notice {} (request id: {})",
                    notice.getId(), requestId);
            return new RemovalResult(DeliveryStatus.SENT,
                    "Google Search Console accepted the removal request (request id: " + requestId + ")",
                    requestId);
        } catch (GoogleRemovalClient.GoogleRemovalException e) {
            logger.error("Google removal request failed for notice {}: {}", notice.getId(), e.getMessage());
            return new RemovalResult(DeliveryStatus.FAILED,
                    "Google Search Console rejected the removal request: " + e.getMessage(), null);
        }
    }
}
