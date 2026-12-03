package com.mopo.service;

import com.mopo.entity.LeakFinding;
import com.mopo.entity.User;
import com.mopo.entity.WatchedFilm;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Stub {@link LeakAlertSender}: logs the alert instead of sending an email.
 * See {@link LeakAlertSender} — no mail provider has been chosen yet, so
 * nothing here invents one or its credentials. The alert itself is still
 * recorded durably as a {@code PiracyAlert} row and is visible in the app.
 */
@Service
public class LoggingLeakAlertSender implements LeakAlertSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingLeakAlertSender.class);

    @Override
    public void sendHighConfidenceAlert(User owner, WatchedFilm film, LeakFinding finding) {
        // STUB — no mail provider configured. Log the alert so it is visible
        // in server logs during development; the in-app PiracyAlert row is
        // the durable record.
        log.warn("EMAIL STUB — no mail provider configured. High-confidence leak alert "
                        + "for {} ({}): {} — confidence {}, url {}",
                owner.getEmail(), film.getTitle(), finding.getTitle(),
                finding.getConfidence(), finding.getSourceUrl());
    }
}
