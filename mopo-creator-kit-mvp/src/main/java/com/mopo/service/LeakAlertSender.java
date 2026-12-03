package com.mopo.service;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.User;
import com.mopo.entity.WatchedFilm;

/**
 * Sends the owner-facing alert for one high-confidence {@link LeakFinding}.
 *
 * <p>There is currently no mail provider configured for MOPO (no
 * {@code spring-boot-starter-mail}, no SMTP settings anywhere in the repo),
 * so the only implementation is {@link LoggingLeakAlertSender}, which logs
 * the alert instead of sending an email — the same deliberate stub pattern
 * as {@link VerificationEmailSender} / {@code LoggingVerificationEmailSender}.
 * The durable record of the alert is the {@code PiracyAlert} row written by
 * {@code PiracyWatchService}; this sender is only the delivery attempt.</p>
 */
public interface LeakAlertSender {

    /** Notify {@code owner} that {@code finding} on {@code film} looks like a real leak. */
    void sendHighConfidenceAlert(User owner, WatchedFilm film, LeakFinding finding);
}
