package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

/**
 * Default {@link TakedownDeliveryPort}: delivers nothing.
 *
 * <p>There is currently no mail provider configured for MOPO (no
 * {@code spring-boot-starter-mail}, no SMTP settings anywhere in the repo),
 * so this implementation logs the full notice text and the intended
 * recipient so a human can send the notice manually. It makes no external
 * calls and always returns {@code NOT_CONFIGURED} — the notice is never
 * marked {@code SENT} by logging alone. When a mail provider is chosen,
 * {@link EmailTakedownDelivery} (wired only if a {@link TakedownMailSender}
 * bean exists) takes over as the primary port.</p>
 */
@Service
public class LoggingTakedownDelivery implements TakedownDeliveryPort {

    private static final Logger logger = LoggerFactory.getLogger(LoggingTakedownDelivery.class);

    @Override
    public DeliveryResult deliver(DmcaTakedownNotice notice) {
        // STUB — no mail provider configured. Log everything a human needs
        // to send this notice by hand; send nothing ourselves.
        logger.warn("DMCA DELIVERY NOT_CONFIGURED — no mail provider configured. " +
                "Notice {} for URL {} would go to {} ({}). Notice text:\n{}",
                notice.getId(), notice.getInfringingUrl(),
                notice.getHostingProvider(), notice.getHostingProviderEmail(),
                notice.getNoticeText());
        return new DeliveryResult(DeliveryStatus.NOT_CONFIGURED,
                "No mail provider configured — notice logged for manual sending, nothing sent");
    }

    @Override
    public String providerName() {
        return "logging";
    }
}
