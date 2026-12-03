package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnBean;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Service;

/**
 * Email-based {@link TakedownDeliveryPort}.
 *
 * <p>Only instantiated when a {@link TakedownMailSender} bean exists
 * ({@code @ConditionalOnBean}) — with no mail provider configured this class
 * is never created and {@link LoggingTakedownDelivery} stays the active port.
 * A delivery counts as {@code SENT} only when the mail provider accepts it
 * (returns a message id); provider errors become {@code FAILED} with the
 * provider response recorded.</p>
 */
@Service
@Primary
@ConditionalOnBean(TakedownMailSender.class)
public class EmailTakedownDelivery implements TakedownDeliveryPort {

    private static final Logger logger = LoggerFactory.getLogger(EmailTakedownDelivery.class);

    private final TakedownMailSender mailSender;

    public EmailTakedownDelivery(TakedownMailSender mailSender) {
        this.mailSender = mailSender;
    }

    @Override
    public DeliveryResult deliver(DmcaTakedownNotice notice) {
        String to = notice.getHostingProviderEmail();
        String subject = "DMCA Takedown Notice — " +
                (notice.getMovieTitle() != null && !notice.getMovieTitle().isBlank()
                        ? notice.getMovieTitle() : notice.getInfringingUrl());
        String body = notice.getNoticeText() != null ? notice.getNoticeText()
                : "Please remove the infringing content at: " + notice.getInfringingUrl();
        try {
            String messageId = mailSender.send(to, subject, body);
            logger.info("DMCA notice {} accepted by mail provider (message id: {})",
                    notice.getId(), messageId);
            return new DeliveryResult(DeliveryStatus.SENT,
                    "Mail provider accepted the notice (message id: " + messageId + ")");
        } catch (TakedownMailSender.MailDeliveryException e) {
            logger.error("DMCA notice {} rejected by mail provider: {}", notice.getId(), e.getMessage());
            return new DeliveryResult(DeliveryStatus.FAILED,
                    "Mail provider rejected the notice: " + e.getMessage());
        }
    }

    @Override
    public String providerName() {
        return "email";
    }
}
