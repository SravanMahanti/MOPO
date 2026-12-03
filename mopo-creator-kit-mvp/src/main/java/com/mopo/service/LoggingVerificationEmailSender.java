package com.mopo.service;

import com.mopo.entity.User;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Stub {@link VerificationEmailSender}: logs the verification link instead of
 * sending an email. See {@link VerificationEmailSender} — no mail provider
 * has been chosen yet, so nothing here invents one or its credentials.
 */
@Service
public class LoggingVerificationEmailSender implements VerificationEmailSender {

    private static final Logger log = LoggerFactory.getLogger(LoggingVerificationEmailSender.class);

    private final String verificationBaseUrl;

    public LoggingVerificationEmailSender(
            @Value("${mopo.email.verification-base-url:http://localhost:8081/api/v1/auth/verify-email?token=}")
            String verificationBaseUrl) {
        this.verificationBaseUrl = verificationBaseUrl;
    }

    @Override
    public void sendVerificationEmail(User user, String rawToken) {
        // STUB — no mail provider configured. Log the link so verification can
        // still be completed from server logs during development.
        log.warn("EMAIL STUB — no mail provider configured. Verification link for {}: {}{}",
                user.getEmail(), verificationBaseUrl, rawToken);
    }
}
