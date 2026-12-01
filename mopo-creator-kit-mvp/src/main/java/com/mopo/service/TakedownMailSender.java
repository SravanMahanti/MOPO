package com.mopo.service;

/**
 * Minimal mail-sending abstraction for DMCA notice delivery.
 *
 * <p>No implementation exists in the repo yet: picking a mail provider
 * (SendGrid, SES, Mailgun, …) and its credentials is a decision for Sravan.
 * When a provider is chosen, add an implementation of this interface as a
 * bean and {@link EmailTakedownDelivery} becomes the active delivery port;
 * until then delivery stays logging-only with an honest
 * {@code NOT_CONFIGURED} status.</p>
 */
public interface TakedownMailSender {

    /**
     * Send one email.
     *
     * @return the provider's message id (proof the provider accepted it)
     * @throws MailDeliveryException if the provider rejects or fails the send
     */
    String send(String to, String subject, String body) throws MailDeliveryException;

    /** Thrown when the mail provider rejects or fails a send. */
    class MailDeliveryException extends RuntimeException {
        public MailDeliveryException(String message) {
            super(message);
        }

        public MailDeliveryException(String message, Throwable cause) {
            super(message, cause);
        }
    }
}
