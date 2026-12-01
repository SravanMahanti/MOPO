package com.mopo.service;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.regex.Pattern;

/**
 * {@link TelegramSource} for public {@code t.me} channels — v1 placeholder.
 *
 * <p>What it does: validates that a configured monitored source is a public
 * {@code https://t.me/<channel>} URL (channel name only; no invite links,
 * no private groups). What it does NOT do: log in to Telegram, join any
 * channel, call any Telegram API, or scrape anything. There is no Telegram
 * credential in the repo, so no live check is possible yet; the watcher says
 * so explicitly instead of pretending to have checked.</p>
 *
 * <p>To make this real later: provide a Telegram Bot API token or MTProto
 * credentials, implement a second {@link TelegramSource} bean, and mark it
 * {@code @Primary}. The service layer only depends on the interface.</p>
 */
@Service
public class PublicTelegramChannelWatcher implements TelegramSource {

    private static final Logger log = LoggerFactory.getLogger(PublicTelegramChannelWatcher.class);

    /** Public channel URL: https://t.me/<name> — name is letters/digits/underscore, 5+ chars. */
    private static final Pattern PUBLIC_CHANNEL_URL =
            Pattern.compile("^https://t\\.me/([A-Za-z0-9_]{5,})/?$");

    /** Extracts the channel name from a public t.me URL, or null if it is not one. */
    public static String extractChannelName(String url) {
        if (url == null) {
            return null;
        }
        var matcher = PUBLIC_CHANNEL_URL.matcher(url.trim());
        return matcher.matches() ? matcher.group(1) : null;
    }

    public static boolean isPublicChannelUrl(String url) {
        return extractChannelName(url) != null;
    }

    @Override
    public ChannelCheckResult checkPublicChannel(String channelUrl) {
        String channel = extractChannelName(channelUrl);
        if (channel == null) {
            return new ChannelCheckResult(false, false,
                    "Not a public t.me channel URL: " + channelUrl);
        }
        // No Telegram credential exists — do not attempt any network access.
        log.info("Telegram channel @{} is configured but cannot be checked yet: "
                        + "no Telegram API credential is configured. "
                        + "Provide a Bot API token / MTProto credentials to enable live checks.",
                channel);
        return new ChannelCheckResult(false, false,
                "Telegram channel @" + channel + " is registered but not yet checkable: "
                        + "no Telegram API credential is configured");
    }
}
