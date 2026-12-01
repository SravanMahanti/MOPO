package com.mopo.service;

/**
 * Abstraction over reading a public Telegram channel for leak posts.
 *
 * <p>Honest boundary (PiracyWatch v1): no Telegram API credential exists in
 * the repo, no channel list was provided, and nothing in this codebase logs
 * in to Telegram, joins a channel, or reads a private channel. The only
 * implementation, {@link PublicTelegramChannelWatcher}, therefore validates
 * that a configured source is a public {@code t.me} URL and reports the
 * check as unavailable until a Telegram credential is provided. A real
 * implementation (Telegram Bot API / MTProto client) can replace it later
 * without touching callers — but that needs Sravan to supply credentials and
 * the channel list first.</p>
 */
public interface TelegramSource {

    /** Result of attempting to check one public channel for new leak posts. */
    record ChannelCheckResult(boolean checked, boolean available, String detail) {
    }

    /**
     * Check a public channel URL (e.g. {@code https://t.me/somechannel}) for
     * new posts mentioning the film. Returns {@code available=false} when the
     * check cannot run (no credentials, invalid URL); never throws for a
     * missing credential.
     */
    ChannelCheckResult checkPublicChannel(String channelUrl);
}
