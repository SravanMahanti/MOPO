package com.mopo.buzz;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class BuzzMetricsServiceTest {

    @Test
    void wilsonIntervalMatchesResearchSampleSizes() {
        // Research: n=800 -> about ±3.5% (95%) at p=0.5; n=2000 -> ±2.2%.
        double[] ci800 = BuzzMetricsService.wilsonInterval(400, 800);
        assertEquals(0.5, (ci800[0] + ci800[1]) / 2, 0.001);
        assertEquals(0.035, (ci800[1] - ci800[0]) / 2, 0.002);

        double[] ci2000 = BuzzMetricsService.wilsonInterval(1000, 2000);
        assertEquals(0.022, (ci2000[1] - ci2000[0]) / 2, 0.002);
    }

    @Test
    void wilsonIntervalStaysInBoundsAtExtremes() {
        double[] all = BuzzMetricsService.wilsonInterval(10, 10);
        assertTrue(all[0] > 0.6 && all[1] <= 1.0);
        double[] none = BuzzMetricsService.wilsonInterval(0, 10);
        assertTrue(none[0] >= 0.0 && none[1] < 0.4);
        double[] empty = BuzzMetricsService.wilsonInterval(0, 0);
        assertArrayEquals(new double[]{0.0, 1.0}, empty);
    }

    @Test
    void shareWithNoDataIsNullNotZero() {
        var share = BuzzMetricsService.share(0, 0);
        assertNull(share.share());
        assertNull(share.ciLow());
        var real = BuzzMetricsService.share(60, 100);
        assertEquals(0.6, real.share(), 1e-9);
        assertTrue(real.ciLow() < 0.6 && real.ciHigh() > 0.6);
    }
}
