package com.mopo.buzz;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestTemplate;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class BuzzQuotaGuardTest {

    @Test
    void searchBucketHardCap() {
        BuzzQuotaGuard guard = new BuzzQuotaGuard(3, 10000, true);
        assertTrue(guard.tryAcquireSearch());
        assertTrue(guard.tryAcquireSearch());
        assertTrue(guard.tryAcquireSearch());
        assertFalse(guard.tryAcquireSearch());
        assertEquals(3, guard.snapshot().searchUsed());
    }

    @Test
    void unitsBucketHardCap() {
        BuzzQuotaGuard guard = new BuzzQuotaGuard(100, 5, true);
        assertTrue(guard.tryAcquireUnits(3));
        assertFalse(guard.tryAcquireUnits(3)); // would exceed
        assertTrue(guard.tryAcquireUnits(2));
        assertFalse(guard.tryAcquireUnits(1));
    }

    @Test
    void upstreamExhaustionStopsEverything() {
        BuzzQuotaGuard guard = new BuzzQuotaGuard(100, 10000, true);
        guard.markUpstreamExhausted();
        assertFalse(guard.tryAcquireSearch());
        assertFalse(guard.tryAcquireUnits(1));
        assertTrue(guard.snapshot().upstreamExhausted());
    }

    @Test
    void youtubeClientDisabledWithoutKeyReturnsEmptyNeverMock() {
        YouTubeBuzzClient client = new YouTubeBuzzClient(
                new RestTemplate(), new ObjectMapper(), new BuzzQuotaGuard(100, 10000, true), "");
        assertFalse(client.isEnabled());
        assertEquals(List.of(), client.searchVideos("anything trailer", 10));
        assertEquals(List.of(), client.videoStats(List.of("abc")));
        assertEquals(List.of(), client.commentThreads("abc", "relevance", 10));
    }
}
