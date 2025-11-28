package com.mopo.repository;

import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class PiracyReportRepositoryTest {

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @Autowired
    private MovieRepository movieRepository;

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

        testMovie = movieRepository.save(new Movie("Test Movie", "Description", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
    }

    @Test
    void testSavePiracyReport() {
        PiracyReport report = new PiracyReport(testMovie, "https://piracy.com/movie", "PiracySite");
        PiracyReport savedReport = piracyReportRepository.save(report);
        
        assertNotNull(savedReport.getId());
        assertEquals(testMovie, savedReport.getMovie());
        assertEquals("https://piracy.com/movie", savedReport.getWebsiteUrl());
    }

    @Test
    void testFindById() {
        PiracyReport report = new PiracyReport(testMovie, "https://piracy.com/movie", "PiracySite");
        PiracyReport savedReport = piracyReportRepository.save(report);

        Optional<PiracyReport> found = piracyReportRepository.findById(savedReport.getId());
        
        assertTrue(found.isPresent());
        assertEquals("PiracySite", found.get().getWebsiteName());
    }

    @Test
    void testFindByMovie() {
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy1.com/movie", "Site1"));
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy2.com/movie", "Site2"));

        List<PiracyReport> reports = piracyReportRepository.findByMovie(testMovie);
        
        assertEquals(2, reports.size());
    }

    @Test
    void testFindByMovieOrderByDetectedAtDesc() {
        PiracyReport older = new PiracyReport(testMovie, "https://piracy1.com/movie", "Site1");
        older.setDetectedAt(LocalDateTime.now().minusDays(2));
        piracyReportRepository.save(older);

        PiracyReport newer = new PiracyReport(testMovie, "https://piracy2.com/movie", "Site2");
        newer.setDetectedAt(LocalDateTime.now());
        piracyReportRepository.save(newer);

        List<PiracyReport> reports = piracyReportRepository.findByMovieOrderByDetectedAtDesc(testMovie);
        
        assertEquals(2, reports.size());
        assertEquals("Site2", reports.get(0).getWebsiteName());
    }

    @Test
    void testFindByReportBatchId() {
        PiracyReport report1 = new PiracyReport(testMovie, "https://piracy1.com/movie", "Site1");
        report1.setReportBatchId("batch-123");
        piracyReportRepository.save(report1);

        PiracyReport report2 = new PiracyReport(testMovie, "https://piracy2.com/movie", "Site2");
        report2.setReportBatchId("batch-123");
        piracyReportRepository.save(report2);

        PiracyReport report3 = new PiracyReport(testMovie, "https://piracy3.com/movie", "Site3");
        report3.setReportBatchId("batch-456");
        piracyReportRepository.save(report3);

        List<PiracyReport> batch123 = piracyReportRepository.findByReportBatchId("batch-123");
        List<PiracyReport> batch456 = piracyReportRepository.findByReportBatchId("batch-456");

        assertEquals(2, batch123.size());
        assertEquals(1, batch456.size());
    }

    @Test
    void testFindByIsActiveTrue() {
        PiracyReport active1 = new PiracyReport(testMovie, "https://active1.com/movie", "Active1");
        active1.setIsActive(true);
        piracyReportRepository.save(active1);

        PiracyReport active2 = new PiracyReport(testMovie, "https://active2.com/movie", "Active2");
        active2.setIsActive(true);
        piracyReportRepository.save(active2);

        PiracyReport inactive = new PiracyReport(testMovie, "https://inactive.com/movie", "Inactive");
        inactive.setIsActive(false);
        piracyReportRepository.save(inactive);

        List<PiracyReport> activeReports = piracyReportRepository.findByIsActiveTrue();

        assertEquals(2, activeReports.size());
    }

    @Test
    void testFindByMovieAndIsActiveTrue() {
        Movie otherMovie = movieRepository.save(new Movie("Other Movie", "Description", "/img/other.jpg", LocalDate.of(2024, 7, 1)));

        PiracyReport active = new PiracyReport(testMovie, "https://active.com/movie", "Active");
        active.setIsActive(true);
        piracyReportRepository.save(active);

        PiracyReport inactive = new PiracyReport(testMovie, "https://inactive.com/movie", "Inactive");
        inactive.setIsActive(false);
        piracyReportRepository.save(inactive);

        PiracyReport otherActive = new PiracyReport(otherMovie, "https://other.com/movie", "Other");
        otherActive.setIsActive(true);
        piracyReportRepository.save(otherActive);

        List<PiracyReport> activeReports = piracyReportRepository.findByMovieAndIsActiveTrue(testMovie);

        assertEquals(1, activeReports.size());
        assertEquals("Active", activeReports.get(0).getWebsiteName());
    }

    @Test
    void testCountByMovie() {
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy1.com/movie", "Site1"));
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy2.com/movie", "Site2"));
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy3.com/movie", "Site3"));

        Long count = piracyReportRepository.countByMovie(testMovie);

        assertEquals(3L, count);
    }

    @Test
    void testCountActiveByMovie() {
        PiracyReport active1 = new PiracyReport(testMovie, "https://active1.com/movie", "Active1");
        active1.setIsActive(true);
        piracyReportRepository.save(active1);

        PiracyReport active2 = new PiracyReport(testMovie, "https://active2.com/movie", "Active2");
        active2.setIsActive(true);
        piracyReportRepository.save(active2);

        PiracyReport inactive = new PiracyReport(testMovie, "https://inactive.com/movie", "Inactive");
        inactive.setIsActive(false);
        piracyReportRepository.save(inactive);

        Long activeCount = piracyReportRepository.countActiveByMovie(testMovie);

        assertEquals(2L, activeCount);
    }

    @Test
    void testCountByContentTypeForMovie() {
        PiracyReport torrent = new PiracyReport(testMovie, "https://torrent.com/movie", "Torrent");
        torrent.setContentType("TORRENT");
        piracyReportRepository.save(torrent);

        PiracyReport streaming1 = new PiracyReport(testMovie, "https://streaming1.com/movie", "Streaming1");
        streaming1.setContentType("STREAMING");
        piracyReportRepository.save(streaming1);

        PiracyReport streaming2 = new PiracyReport(testMovie, "https://streaming2.com/movie", "Streaming2");
        streaming2.setContentType("STREAMING");
        piracyReportRepository.save(streaming2);

        List<Object[]> contentTypeCounts = piracyReportRepository.countByContentTypeForMovie(testMovie);

        assertEquals(2, contentTypeCounts.size());
    }

    @Test
    void testCountByRiskLevelForMovie() {
        PiracyReport high = new PiracyReport(testMovie, "https://high.com/movie", "High");
        high.setRiskLevel("HIGH");
        piracyReportRepository.save(high);

        PiracyReport medium1 = new PiracyReport(testMovie, "https://medium1.com/movie", "Medium1");
        medium1.setRiskLevel("MEDIUM");
        piracyReportRepository.save(medium1);

        PiracyReport medium2 = new PiracyReport(testMovie, "https://medium2.com/movie", "Medium2");
        medium2.setRiskLevel("MEDIUM");
        piracyReportRepository.save(medium2);

        List<Object[]> riskLevelCounts = piracyReportRepository.countByRiskLevelForMovie(testMovie);

        assertEquals(2, riskLevelCounts.size());
    }

    @Test
    void testFindByDetectedAtAfter() {
        PiracyReport older = new PiracyReport(testMovie, "https://older.com/movie", "Older");
        older.setDetectedAt(LocalDateTime.now().minusDays(5));
        piracyReportRepository.save(older);

        PiracyReport newer = new PiracyReport(testMovie, "https://newer.com/movie", "Newer");
        newer.setDetectedAt(LocalDateTime.now().minusDays(1));
        piracyReportRepository.save(newer);

        List<PiracyReport> recentReports = piracyReportRepository.findByDetectedAtAfter(LocalDateTime.now().minusDays(3));

        assertEquals(1, recentReports.size());
        assertEquals("Newer", recentReports.get(0).getWebsiteName());
    }

    @Test
    void testExistsByMovieAndWebsiteUrl() {
        piracyReportRepository.save(new PiracyReport(testMovie, "https://piracy.com/movie", "PiracySite"));

        assertTrue(piracyReportRepository.existsByMovieAndWebsiteUrl(testMovie, "https://piracy.com/movie"));
        assertFalse(piracyReportRepository.existsByMovieAndWebsiteUrl(testMovie, "https://other.com/movie"));
    }

    @Test
    void testDeletePiracyReport() {
        PiracyReport report = new PiracyReport(testMovie, "https://piracy.com/movie", "PiracySite");
        PiracyReport savedReport = piracyReportRepository.save(report);
        Long reportId = savedReport.getId();

        piracyReportRepository.deleteById(reportId);

        assertFalse(piracyReportRepository.findById(reportId).isPresent());
    }
}
