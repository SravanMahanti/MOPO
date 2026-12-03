package com.mopo.service;

import com.mopo.entity.User;

/**
 * Sends the email-verification message for a newly registered user.
 *
 * <p>There is currently no mail provider configured for MOPO (no
 * {@code spring-boot-starter-mail}, no SMTP settings anywhere in the repo),
 * so the only implementation is {@link LoggingVerificationEmailSender}, which
 * logs the verification link instead of sending it. That is a deliberate
 * stub: picking a mail provider (SendGrid, SES, Mailgun, …) and its
 * credentials is a decision for Sravan, not something to invent here.
 * When a provider is chosen, add a real implementation of this interface
 * and keep the logging one for dev/test only.</p>
 */
public interface VerificationEmailSender {

    /** Deliver the verification link for {@code user} carrying {@code rawToken}. */
    void sendVerificationEmail(User user, String rawToken);
}
