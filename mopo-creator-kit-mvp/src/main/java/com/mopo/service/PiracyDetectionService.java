package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class PiracyDetectionService {

    private static final Logger logger = LoggerFactory.getLogger(PiracyDetectionService.class);

    private final PiracyReportRepository piracyReportRepository;
    private final MovieRepository movieRepository;
    private final AiPiracyAnalysisService aiPiracyAnalysisService;

    // Common piracy-related keywords
    private static final String[] PIRACY_KEYWORDS = {
        "download", "torrent", "free watch", "full movie", "hd movie", 
        "watch online", "streaming free", "pirated", "leaked", "cam print"
    };

    // Known piracy domains (simplified list for demo)
    private static final String[] KNOWN_PIRACY_DOMAINS = {
        "1337x.to", "rarbg.to", "piratebay", "yts", "fmovies",
        "123movies", "putlocker", "gomovies", "tamilrockers", "movierulz",
        "filmyzilla", "mp4moviez", "khatrimaza", "worldfree4u", "bolly4u"
    };

    public PiracyDetectionService(PiracyReportRepository piracyReportRepository,
                                   MovieRepository movieRepository,
                                   AiPiracyAnalysisService aiPiracyAnalysisService) {
        this.piracyReportRepository = piracyReportRepository;
        this.movieRepository = movieRepository;
        this.aiPiracyAnalysisService = aiPiracyAnalysisService;
    }

    /**
     * Perform a piracy scan for a movie
     * In a real implementation, this would use web scraping or search APIs
     * For demo purposes, we simulate the detection
     */
    @Transactional
    public List<PiracyReport> scanForPiracy(Long movieId, String additionalSearchQuery) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }

        Movie movie = movieOpt.get();
        String batchId = UUID.randomUUID().toString();
        List<PiracyReport> reports = new ArrayList<>();

        // Build search query
        String searchQuery = movie.getTitle();
        if (additionalSearchQuery != null && !additionalSearchQuery.isBlank()) {
            searchQuery += " " + additionalSearchQuery;
        }

        // Simulate detection - In production, use actual web search APIs
        reports.addAll(simulatePiracyDetection(movie, searchQuery, batchId));

        return reports;
    }

    /**
     * Simulates piracy detection for demo purposes.
     * Content type, risk level and description are now determined by the
     * AI analysis model rather than chosen at random.
     * In production this would integrate with:
     * - Google Custom Search API
     * - Web scraping services
     * - DMCA monitoring services
     */
    private List<PiracyReport> simulatePiracyDetection(Movie movie, String searchQuery, String batchId) {
        List<PiracyReport> detectedReports = new ArrayList<>();
        Random random = new Random();

        // Simulate finding piracy links
        String[] simulatedSites = {
            "1337x.to", "piratebay.org", "yts.mx", "tamilrockers.ws",
            "movierulz.com", "filmyzilla.com", "mp4moviez.net", "khatrimaza.org"
        };

        // Generate 5-15 simulated reports
        int numReports = 5 + random.nextInt(11);
        
        for (int i = 0; i < numReports; i++) {
            String site = simulatedSites[random.nextInt(simulatedSites.length)];
            String url = "https://" + site + "/" + movie.getTitle().toLowerCase().replace(" ", "-") + "-" + 
                        (2024 + random.nextInt(2)) + "-download";
            
            // Check if this URL was already reported
            if (piracyReportRepository.existsByMovieAndWebsiteUrl(movie, url)) {
                continue;
            }

            String pageTitle = movie.getTitle() + " Full Movie Download HD";
            String description = "Found pirated content of " + movie.getTitle() +
                                 " available for illegal download/streaming on " + site;

            // Use the AI model to classify this candidate
            AiPiracyAnalysisService.AiAnalysisResult aiResult =
                aiPiracyAnalysisService.analyze(url, site, pageTitle, description);

            PiracyReport report = new PiracyReport();
            report.setMovie(movie);
            report.setSearchQuery(searchQuery);
            report.setWebsiteUrl(url);
            report.setWebsiteName(site);
            report.setPageTitle(pageTitle);
            report.setDescription(description);
            report.setContentType(aiResult.getContentType());
            report.setDetectionSource("AI Web Scan");
            report.setRiskLevel(aiResult.getRiskLevel());
            report.setAiConfidenceScore(aiResult.getConfidenceScore());
            report.setAiAnalysisSummary(aiResult.getAnalysisSummary());
            report.setReportBatchId(batchId);
            report.setIsActive(true);
            report.setDetectedAt(LocalDateTime.now());

            detectedReports.add(piracyReportRepository.save(report));
        }

        return detectedReports;
    }

    public List<PiracyReport> getReportsForMovie(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }
        return piracyReportRepository.findByMovieOrderByDetectedAtDesc(movieOpt.get());
    }

    public Map<String, Object> getPiracyStatistics(Long movieId) {
        Map<String, Object> stats = new HashMap<>();
        
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return stats;
        }
        
        Movie movie = movieOpt.get();
        
        Long totalReports = piracyReportRepository.countByMovie(movie);
        Long activeReports = piracyReportRepository.countActiveByMovie(movie);
        
        stats.put("totalReports", totalReports != null ? totalReports : 0L);
        stats.put("activeReports", activeReports != null ? activeReports : 0L);
        
        // Content type breakdown
        List<Object[]> byContentType = piracyReportRepository.countByContentTypeForMovie(movie);
        Map<String, Long> contentTypeMap = new HashMap<>();
        for (Object[] row : byContentType) {
            contentTypeMap.put((String) row[0], ((Number) row[1]).longValue());
        }
        stats.put("byContentType", contentTypeMap);
        
        // Risk level breakdown
        List<Object[]> byRiskLevel = piracyReportRepository.countByRiskLevelForMovie(movie);
        Map<String, Long> riskLevelMap = new HashMap<>();
        for (Object[] row : byRiskLevel) {
            riskLevelMap.put((String) row[0], ((Number) row[1]).longValue());
        }
        stats.put("byRiskLevel", riskLevelMap);
        
        return stats;
    }

    /**
     * Generate Excel report of piracy findings
     */
    public byte[] generateExcelReport(Long movieId) throws IOException {
        List<PiracyReport> reports = getReportsForMovie(movieId);
        
        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Piracy Report");
            
            // Create header style
            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            
            // Create headers
            Row headerRow = sheet.createRow(0);
            String[] headers = {
                "S.No", "Website Name", "Website URL", "Page Title", 
                "Content Type", "Risk Level", "AI Confidence (%)", "Detection Source",
                "Description", "Detected At", "Status"
            };
            
            for (int i = 0; i < headers.length; i++) {
                Cell cell = headerRow.createCell(i);
                cell.setCellValue(headers[i]);
                cell.setCellStyle(headerStyle);
            }
            
            // Create data rows
            int rowNum = 1;
            DateTimeFormatter formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
            
            for (PiracyReport report : reports) {
                Row row = sheet.createRow(rowNum);
                
                row.createCell(0).setCellValue(rowNum);
                row.createCell(1).setCellValue(report.getWebsiteName() != null ? report.getWebsiteName() : "");
                row.createCell(2).setCellValue(report.getWebsiteUrl() != null ? report.getWebsiteUrl() : "");
                row.createCell(3).setCellValue(report.getPageTitle() != null ? report.getPageTitle() : "");
                row.createCell(4).setCellValue(report.getContentType() != null ? report.getContentType() : "");
                row.createCell(5).setCellValue(report.getRiskLevel() != null ? report.getRiskLevel() : "");
                row.createCell(6).setCellValue(report.getAiConfidenceScore() != null
                    ? Math.round(report.getAiConfidenceScore() * 100) + "%"
                    : "N/A");
                row.createCell(7).setCellValue(report.getDetectionSource() != null ? report.getDetectionSource() : "");
                row.createCell(8).setCellValue(report.getDescription() != null ? report.getDescription() : "");
                row.createCell(9).setCellValue(report.getDetectedAt() != null ? report.getDetectedAt().format(formatter) : "");
                row.createCell(10).setCellValue(Boolean.TRUE.equals(report.getIsActive()) ? "Active" : "Inactive");
                
                rowNum++;
            }
            
            // Auto-size columns
            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }
            
            // Add summary sheet
            Sheet summarySheet = workbook.createSheet("Summary");
            Map<String, Object> stats = getReportsForMovie(movieId).isEmpty() ? 
                new HashMap<>() : getPiracyStatistics(movieId);
            
            Row summaryHeader = summarySheet.createRow(0);
            summaryHeader.createCell(0).setCellValue("Piracy Report Summary");
            
            summarySheet.createRow(2).createCell(0).setCellValue("Total Reports Found: " + reports.size());
            summarySheet.createRow(3).createCell(0).setCellValue("Report Generated: " + LocalDateTime.now().format(formatter));
            
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            workbook.write(outputStream);
            return outputStream.toByteArray();
        }
    }

    @Transactional
    public void markReportInactive(Long reportId) {
        piracyReportRepository.findById(reportId).ifPresent(report -> {
            report.setIsActive(false);
            report.setLastCheckedAt(LocalDateTime.now());
            piracyReportRepository.save(report);
        });
    }
}
