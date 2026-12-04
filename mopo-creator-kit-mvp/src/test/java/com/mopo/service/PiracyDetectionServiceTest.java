package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TicketSalesRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.io.IOException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PiracyDetectionServiceTest {

    @Autowired
    private PiracyDetectionService piracyDetectionService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    private Movie testMovie;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        movieRatingRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRepository.deleteAll();

        testMovie = movieRepository.save(new Movie("Test Movie", "A great movie", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
    }

    @Test
    void testScanForPiracy() {
        List<PiracyReport> reports = piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        assertNotNull(reports);
        assertFalse(reports.isEmpty());
        // Simulated scan draws 5–15 reports but skips duplicate URLs (only
        // 8 sites x 2 years of distinct URLs), so the lower bound the code
        // guarantees is 1, not 5 — asserting >= 5 is flaky by construction.
        assertTrue(reports.size() >= 1 && reports.size() <= 15);
        
        for (PiracyReport report : reports) {
            assertEquals(testMovie, report.getMovie());
            assertNotNull(report.getWebsiteUrl());
            assertNotNull(report.getWebsiteName());
            assertNotNull(report.getContentType());
            assertNotNull(report.getRiskLevel());
            assertTrue(report.getIsActive());
        }
    }

    @Test
    void testScanForPiracyWithAdditionalQuery() {
        List<PiracyReport> reports = piracyDetectionService.scanForPiracy(testMovie.getId(), "HD download");

        assertNotNull(reports);
        assertFalse(reports.isEmpty());
        
        // All reports should have the search query that includes the additional query
        for (PiracyReport report : reports) {
            assertNotNull(report.getSearchQuery());
            assertTrue(report.getSearchQuery().contains(testMovie.getTitle()));
        }
    }

    @Test
    void testScanForPiracyNonExistentMovie() {
        List<PiracyReport> reports = piracyDetectionService.scanForPiracy(999L, null);

        assertNotNull(reports);
        assertTrue(reports.isEmpty());
    }

    @Test
    void testScanForPiracyDoesNotDuplicateUrls() {
        // First scan
        List<PiracyReport> firstScan = piracyDetectionService.scanForPiracy(testMovie.getId(), null);
        int firstScanCount = firstScan.size();

        // Second scan - should not create duplicates for same URLs
        List<PiracyReport> secondScan = piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        // Second scan might create some new reports, but not duplicates
        List<PiracyReport> allReports = piracyReportRepository.findByMovie(testMovie);
        
        // Count unique URLs
        long uniqueUrls = allReports.stream()
            .map(PiracyReport::getWebsiteUrl)
            .distinct()
            .count();
        
        assertEquals(allReports.size(), uniqueUrls);
    }

    @Test
    void testGetReportsForMovie() {
        piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        List<PiracyReport> reports = piracyDetectionService.getReportsForMovie(testMovie.getId());

        assertNotNull(reports);
        assertFalse(reports.isEmpty());
    }

    @Test
    void testGetReportsForMovieNonExistent() {
        List<PiracyReport> reports = piracyDetectionService.getReportsForMovie(999L);

        assertNotNull(reports);
        assertTrue(reports.isEmpty());
    }

    @Test
    void testGetReportsForMovieEmpty() {
        List<PiracyReport> reports = piracyDetectionService.getReportsForMovie(testMovie.getId());

        assertNotNull(reports);
        assertTrue(reports.isEmpty());
    }

    @Test
    void testGetPiracyStatistics() {
        piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        Map<String, Object> stats = piracyDetectionService.getPiracyStatistics(testMovie.getId());

        assertNotNull(stats);
        assertNotNull(stats.get("totalReports"));
        assertNotNull(stats.get("activeReports"));
        assertNotNull(stats.get("byContentType"));
        assertNotNull(stats.get("byRiskLevel"));
        
        Long totalReports = (Long) stats.get("totalReports");
        assertTrue(totalReports > 0);
    }

    @Test
    void testGetPiracyStatisticsNonExistentMovie() {
        Map<String, Object> stats = piracyDetectionService.getPiracyStatistics(999L);

        assertNotNull(stats);
        assertTrue(stats.isEmpty());
    }

    @Test
    void testGetPiracyStatisticsEmpty() {
        Map<String, Object> stats = piracyDetectionService.getPiracyStatistics(testMovie.getId());

        assertNotNull(stats);
        assertEquals(0L, stats.get("totalReports"));
        assertEquals(0L, stats.get("activeReports"));
    }

    @Test
    void testGenerateExcelReport() throws IOException {
        piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        byte[] excelData = piracyDetectionService.generateExcelReport(testMovie.getId());

        assertNotNull(excelData);
        assertTrue(excelData.length > 0);
        
        // Check for Excel file signature (XLSX files start with PK)
        assertEquals((byte) 'P', excelData[0]);
        assertEquals((byte) 'K', excelData[1]);
    }

    @Test
    void testGenerateExcelReportEmpty() throws IOException {
        byte[] excelData = piracyDetectionService.generateExcelReport(testMovie.getId());

        assertNotNull(excelData);
        assertTrue(excelData.length > 0);
    }

    @Test
    void testMarkReportInactive() {
        List<PiracyReport> reports = piracyDetectionService.scanForPiracy(testMovie.getId(), null);
        assertFalse(reports.isEmpty());
        
        PiracyReport report = reports.get(0);
        Long reportId = report.getId();
        assertTrue(report.getIsActive());

        piracyDetectionService.markReportInactive(reportId);

        PiracyReport updatedReport = piracyReportRepository.findById(reportId).orElse(null);
        assertNotNull(updatedReport);
        assertFalse(updatedReport.getIsActive());
        assertNotNull(updatedReport.getLastCheckedAt());
    }

    @Test
    void testMarkReportInactiveNonExistent() {
        // Should not throw exception
        piracyDetectionService.markReportInactive(999L);
    }

    @Test
    void testContentTypes() {
        piracyDetectionService.scanForPiracy(testMovie.getId(), null);
        List<PiracyReport> reports = piracyDetectionService.getReportsForMovie(testMovie.getId());

        String[] validContentTypes = {"TORRENT", "STREAMING", "DOWNLOAD", "CAM_PRINT"};
        for (PiracyReport report : reports) {
            String contentType = report.getContentType();
            boolean isValid = false;
            for (String valid : validContentTypes) {
                if (valid.equals(contentType)) {
                    isValid = true;
                    break;
                }
            }
            assertTrue(isValid, "Invalid content type: " + contentType);
        }
    }

    @Test
    void testRiskLevels() {
        piracyDetectionService.scanForPiracy(testMovie.getId(), null);
        List<PiracyReport> reports = piracyDetectionService.getReportsForMovie(testMovie.getId());

        String[] validRiskLevels = {"HIGH", "MEDIUM", "LOW"};
        for (PiracyReport report : reports) {
            String riskLevel = report.getRiskLevel();
            boolean isValid = false;
            for (String valid : validRiskLevels) {
                if (valid.equals(riskLevel)) {
                    isValid = true;
                    break;
                }
            }
            assertTrue(isValid, "Invalid risk level: " + riskLevel);
        }
    }

    @Test
    void testReportBatchId() {
        List<PiracyReport> reports = piracyDetectionService.scanForPiracy(testMovie.getId(), null);

        assertFalse(reports.isEmpty());
        String batchId = reports.get(0).getReportBatchId();
        assertNotNull(batchId);
        
        // All reports from the same scan should have the same batch ID
        for (PiracyReport report : reports) {
            assertEquals(batchId, report.getReportBatchId());
        }
    }

    @Test
    void testStatisticsByContentType() {
        // Add some reports manually to test statistics
        PiracyReport torrent = new PiracyReport(testMovie, "https://torrent.com/movie", "Torrent Site");
        torrent.setContentType("TORRENT");
        torrent.setRiskLevel("HIGH");
        piracyReportRepository.save(torrent);

        PiracyReport streaming1 = new PiracyReport(testMovie, "https://stream1.com/movie", "Stream1");
        streaming1.setContentType("STREAMING");
        streaming1.setRiskLevel("MEDIUM");
        piracyReportRepository.save(streaming1);

        PiracyReport streaming2 = new PiracyReport(testMovie, "https://stream2.com/movie", "Stream2");
        streaming2.setContentType("STREAMING");
        streaming2.setRiskLevel("LOW");
        piracyReportRepository.save(streaming2);

        Map<String, Object> stats = piracyDetectionService.getPiracyStatistics(testMovie.getId());

        @SuppressWarnings("unchecked")
        Map<String, Long> byContentType = (Map<String, Long>) stats.get("byContentType");
        assertNotNull(byContentType);
        assertEquals(1L, byContentType.get("TORRENT"));
        assertEquals(2L, byContentType.get("STREAMING"));
    }
}
