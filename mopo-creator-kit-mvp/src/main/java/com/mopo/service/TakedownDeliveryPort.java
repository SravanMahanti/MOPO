package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;

/**
 * Delivers a DMCA takedown notice to the hosting provider.
 *
 * <p>Implementations return an honest outcome — they never claim a delivery
 * happened when it did not. A delivery counts as {@code SENT} only when the
 * underlying channel accepted it (e.g. the mail provider returned a message
 * id). When no channel is configured the implementation returns
 * {@code NOT_CONFIGURED} and nothing is sent. Persisting the attempt receipt
 * is the caller's job ({@link TakedownSubmissionService}), so every channel
 * gets exactly one receipt per attempt.</p>
 */
public interface TakedownDeliveryPort {

    /** Outcome of one delivery attempt. */
    enum DeliveryStatus {
        QUEUED,
        SENT,
        DELIVERED,
        FAILED,
        NOT_CONFIGURED
    }

    /** Result of one delivery attempt, including the provider's response. */
    record DeliveryResult(DeliveryStatus status, String providerResponse) {
    }

    /** Attempt to deliver {@code notice}; never throws for a failed delivery. */
    DeliveryResult deliver(DmcaTakedownNotice notice);

    /** Human-readable name of the channel (e.g. "logging", "email"). */
    String providerName();
}
