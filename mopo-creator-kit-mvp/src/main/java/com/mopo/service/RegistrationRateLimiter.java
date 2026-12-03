package com.mopo.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Minimal in-app rate limiting for registration (Phase 1).
 *
 * <p>Per-IP sliding window: at most {@code maxAttempts} registration attempts
 * per {@code windowMinutes} (defaults 10 per 60 minutes, configurable via
 * {@code mopo.registration.rate-limit.*}). Attempts are counted before any
 * other validation, so even invalid requests consume budget — an attacker
 * cannot probe passwords or emails for free. State is in-memory only: it
 * resets on restart and is not shared across instances. That is acceptable
 * for a single-instance deploy; a distributed store (Redis) is the upgrade
 * path if MOPO ever runs multiple backend instances — deliberately NOT added
 * here (no new paid service).</p>
 *
 * <p>Both register endpoints are rate-limited: the API register
 * ({@code POST /api/v1/auth/register}) and the legacy Thymeleaf form
 * register ({@code POST /register}, hardened in Phase 2, WS3).</p>
 */
@Service
public class RegistrationRateLimiter {

    private final int maxAttempts;
    private final Duration window;
    private final ConcurrentHashMap<String, Deque<Instant>> attemptsByIp = new ConcurrentHashMap<>();
    private Clock clock = Clock.systemUTC();

    public RegistrationRateLimiter(
            @Value("${mopo.registration.rate-limit.max-attempts:10}") int maxAttempts,
            @Value("${mopo.registration.rate-limit.window-minutes:60}") long windowMinutes) {
        this.maxAttempts = maxAttempts;
        this.window = Duration.ofMinutes(windowMinutes);
    }

    /** Test hook: control time without waiting out the window. */
    void setClock(Clock clock) {
        this.clock = clock;
    }

    /**
     * Records one registration attempt from {@code clientIp} and returns
     * {@code true} if it is within the limit, {@code false} when the caller
     * must be rejected with HTTP 429.
     */
    public boolean tryRegister(String clientIp) {
        String key = clientIp == null || clientIp.isBlank() ? "unknown" : clientIp.trim();
        Instant now = Instant.now(clock);
        Deque<Instant> attempts = attemptsByIp.computeIfAbsent(key, k -> new ArrayDeque<>());
        synchronized (attempts) {
            Instant cutoff = now.minus(window);
            while (!attempts.isEmpty() && attempts.peekFirst().isBefore(cutoff)) {
                attempts.pollFirst();
            }
            if (attempts.size() >= maxAttempts) {
                return false;
            }
            attempts.addLast(now);
            return true;
        }
    }
}
