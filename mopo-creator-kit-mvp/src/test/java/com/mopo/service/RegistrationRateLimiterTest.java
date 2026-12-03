package com.mopo.service;

import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;

class RegistrationRateLimiterTest {

    private static final Instant T0 = Instant.parse("2026-11-30T12:00:00Z");

    @Test
    void allowsUpToMaxAttemptsThenRejects() {
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(3, 60);
        assertTrue(limiter.tryRegister("1.2.3.4"));
        assertTrue(limiter.tryRegister("1.2.3.4"));
        assertTrue(limiter.tryRegister("1.2.3.4"));
        assertFalse(limiter.tryRegister("1.2.3.4"));
    }

    @Test
    void limitsArePerIp() {
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(1, 60);
        assertTrue(limiter.tryRegister("1.1.1.1"));
        assertFalse(limiter.tryRegister("1.1.1.1"));
        assertTrue(limiter.tryRegister("2.2.2.2"));
    }

    @Test
    void windowSlidesAndAttemptsExpire() {
        AtomicReference<Instant> now = new AtomicReference<>(T0);
        Clock clock = new Clock() {
            @Override
            public ZoneId getZone() {
                return ZoneOffset.UTC;
            }

            @Override
            public Clock withZone(ZoneId zone) {
                return this;
            }

            @Override
            public Instant instant() {
                return now.get();
            }
        };
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(2, 60);
        limiter.setClock(clock);

        assertTrue(limiter.tryRegister("9.9.9.9"));
        assertTrue(limiter.tryRegister("9.9.9.9"));
        assertFalse(limiter.tryRegister("9.9.9.9"));

        // 61 minutes later the old attempts have expired: budget is back.
        now.set(T0.plus(Duration.ofMinutes(61)));
        assertTrue(limiter.tryRegister("9.9.9.9"));
        assertTrue(limiter.tryRegister("9.9.9.9"));
        assertFalse(limiter.tryRegister("9.9.9.9"));
    }

    @Test
    void nullOrBlankIpDoesNotThrow() {
        RegistrationRateLimiter limiter = new RegistrationRateLimiter(1, 60);
        assertTrue(limiter.tryRegister(null));
        assertFalse(limiter.tryRegister(""));
    }
}
