package com.mopo.entity;

/**
 * Where a {@link LeakFinding} came from.
 *
 * <ul>
 *   <li>WEB_SEARCH — a SerpAPI web-search result (live when SerpAPI is configured).</li>
 *   <li>TELEGRAM_CHANNEL — a public t.me channel configured as a monitored source.
 *       v1 only records the channel as a source; no Telegram API credential exists,
 *       so no automatic channel reading happens (see {@code PublicTelegramChannelWatcher}).</li>
 *   <li>MANUAL_ENTRY — a leak report typed in by the film's owner.</li>
 * </ul>
 */
public enum LeakSource {
    WEB_SEARCH,
    TELEGRAM_CHANNEL,
    MANUAL_ENTRY
}
