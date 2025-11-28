package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class PiracyReportTest {

    @Test
    void testDefaultConstructor() {
        PiracyReport report = new PiracyReport();
        
        assertNull(report.getId());
        assertNull(report.getMovie());
        assertNull(report.getSearchQuery());
        assertNull(report.getWebsiteUrl());
        assertNull(report.getWebsiteName());
        assertNull(report.getPageTitle());
        assertNull(report.getDescription());
        assertNull(report.getContentType());
        assertNull(report.getDetectionSource());
        assertNull(report.getRiskLevel());
        assertNotNull(report.getDetectedAt());
        assertTrue(report.getIsActive());
        assertNull(report.getLastCheckedAt());
        assertNull(report.getReportBatchId());
    }

    @Test
    void testParameterizedConstructor() {
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        PiracyReport report = new PiracyReport(movie, "https://piracy.com/movie", "PiracySite");
        
        assertEquals(movie, report.getMovie());
        assertEquals("https://piracy.com/movie", report.getWebsiteUrl());
        assertEquals("PiracySite", report.getWebsiteName());
        assertNotNull(report.getDetectedAt());
        assertTrue(report.getIsActive());
    }

    @Test
    void testSettersAndGetters() {
        PiracyReport report = new PiracyReport();
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        LocalDateTime detectedAt = LocalDateTime.of(2024, 6, 15, 10, 30);
        LocalDateTime lastCheckedAt = LocalDateTime.of(2024, 6, 16, 12, 0);
        
        report.setId(1L);
        report.setMovie(movie);
        report.setSearchQuery("Test Movie download");
        report.setWebsiteUrl("https://piracy-site.com/movie");
        report.setWebsiteName("PiracySite");
        report.setPageTitle("Download Test Movie HD");
        report.setDescription("Found pirated copy of movie");
        report.setContentType("TORRENT");
        report.setDetectionSource("Web Scan");
        report.setRiskLevel("HIGH");
        report.setDetectedAt(detectedAt);
        report.setIsActive(true);
        report.setLastCheckedAt(lastCheckedAt);
        report.setReportBatchId("batch-123");
        
        assertEquals(1L, report.getId());
        assertEquals(movie, report.getMovie());
        assertEquals("Test Movie download", report.getSearchQuery());
        assertEquals("https://piracy-site.com/movie", report.getWebsiteUrl());
        assertEquals("PiracySite", report.getWebsiteName());
        assertEquals("Download Test Movie HD", report.getPageTitle());
        assertEquals("Found pirated copy of movie", report.getDescription());
        assertEquals("TORRENT", report.getContentType());
        assertEquals("Web Scan", report.getDetectionSource());
        assertEquals("HIGH", report.getRiskLevel());
        assertEquals(detectedAt, report.getDetectedAt());
        assertTrue(report.getIsActive());
        assertEquals(lastCheckedAt, report.getLastCheckedAt());
        assertEquals("batch-123", report.getReportBatchId());
    }

    @Test
    void testSetIsActiveFalse() {
        PiracyReport report = new PiracyReport();
        report.setIsActive(false);
        
        assertFalse(report.getIsActive());
    }

    @Test
    void testDetectedAtIsSetOnCreation() {
        LocalDateTime before = LocalDateTime.now();
        PiracyReport report = new PiracyReport();
        LocalDateTime after = LocalDateTime.now();
        
        assertNotNull(report.getDetectedAt());
        assertTrue(!report.getDetectedAt().isBefore(before));
        assertTrue(!report.getDetectedAt().isAfter(after));
    }

    @Test
    void testContentTypes() {
        PiracyReport report = new PiracyReport();
        
        report.setContentType("STREAMING");
        assertEquals("STREAMING", report.getContentType());
        
        report.setContentType("DOWNLOAD");
        assertEquals("DOWNLOAD", report.getContentType());
        
        report.setContentType("TORRENT");
        assertEquals("TORRENT", report.getContentType());
        
        report.setContentType("CAM_PRINT");
        assertEquals("CAM_PRINT", report.getContentType());
    }

    @Test
    void testRiskLevels() {
        PiracyReport report = new PiracyReport();
        
        report.setRiskLevel("HIGH");
        assertEquals("HIGH", report.getRiskLevel());
        
        report.setRiskLevel("MEDIUM");
        assertEquals("MEDIUM", report.getRiskLevel());
        
        report.setRiskLevel("LOW");
        assertEquals("LOW", report.getRiskLevel());
    }
}
