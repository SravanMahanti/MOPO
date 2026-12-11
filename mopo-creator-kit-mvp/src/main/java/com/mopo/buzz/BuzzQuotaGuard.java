package com.mopo.buzz;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * Hard in-memory caps for YouTube Data API v3 quota (research, Dec 11 2026:
 * 100 search.list calls/day in its own bucket, 10,000 units/day for all
 * other endpoints, reset midnight PT). Counters are per-instance and reset
 * on restart — they are a safety brake against runaway ingest loops, not
 * an accounting ledger; Google's console remains the source of truth.
 * No quota evasion: one project, one key, caps at or below the defaults.
 */
@Component
public class BuzzQuotaGuard {

    static final ZoneId QUOTA_ZONE = ZoneId.of("America/Los_Angeles");

    private final int searchDailyCap;
    private final int unitsDailyCap;
    private final AtomicInteger searchUsed = new AtomicInteger();
    private final AtomicInteger unitsUsed = new AtomicInteger();
    private volatile LocalDate counterDay = LocalDate.now(QUOTA_ZONE);
    private volatile boolean upstreamExhausted;

    @Autowired
    public BuzzQuotaGuard(
            @Value("${mopo.buzz.youtube.search-daily-cap:100}") int searchDailyCap,
            @Value("${mopo.buzz.youtube.units-daily-cap:10000}") int unitsDailyCap) {
        this.searchDailyCap = Math.max(0, searchDailyCap);
        this.unitsDailyCap = Math.max(0, unitsDailyCap);
    }

    /** Test/manual constructor with explicit caps. */
    public BuzzQuotaGuard(int searchDailyCap, int unitsDailyCap, boolean unused) {
        this.searchDailyCap = Math.max(0, searchDailyCap);
        this.unitsDailyCap = Math.max(0, unitsDailyCap);
    }

    private void rollDayIfNeeded() {
        LocalDate today = LocalDate.now(QUOTA_ZONE);
        if (!today.equals(counterDay)) {
            synchronized (this) {
                if (!today.equals(counterDay)) {
                    counterDay = today;
                    searchUsed.set(0);
                    unitsUsed.set(0);
                    upstreamExhausted = false;
                }
            }
        }
    }

    /** Reserve one search.list call. False = cap hit, caller must not call. */
    public boolean tryAcquireSearch() {
        rollDayIfNeeded();
        if (upstreamExhausted) return false;
        while (true) {
            int cur = searchUsed.get();
            if (cur >= searchDailyCap) return false;
            if (searchUsed.compareAndSet(cur, cur + 1)) return true;
        }
    }

    /** Reserve {@code units} of the shared unit bucket (most reads = 1). */
    public boolean tryAcquireUnits(int units) {
        rollDayIfNeeded();
        if (upstreamExhausted || units <= 0) return !upstreamExhausted && units <= 0;
        while (true) {
            int cur = unitsUsed.get();
            if (cur + units > unitsDailyCap) return false;
            if (unitsUsed.compareAndSet(cur, cur + units)) return true;
        }
    }

    /** Google told us quota is gone (403 quotaExceeded) — stop until reset. */
    public void markUpstreamExhausted() {
        upstreamExhausted = true;
    }

    public record Snapshot(int searchUsed, int searchDailyCap, int unitsUsed,
                           int unitsDailyCap, boolean upstreamExhausted, String quotaDay) {
    }

    public Snapshot snapshot() {
        rollDayIfNeeded();
        return new Snapshot(searchUsed.get(), searchDailyCap, unitsUsed.get(),
                unitsDailyCap, upstreamExhausted, counterDay.toString());
    }
}
