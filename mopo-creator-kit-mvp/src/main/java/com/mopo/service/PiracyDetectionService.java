package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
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
    private final SerpApiService serpApiService;

    public PiracyDetectionService(PiracyReportRepository piracyReportRepository,
                                   MovieRepository movieRepository,
                                   AiPiracyAnalysisService aiPiracyAnalysisService,
                                   SerpApiService serpApiService) {
        this.piracyReportRepository = piracyReportRepository;
        this.movieRepository = movieRepository;
        this.aiPiracyAnalysisService = aiPiracyAnalysisService;
        this.serpApiService = serpApiService;
    }

    /**
     * Perform a piracy scan for a movie.
     *
     * <p>When SerpAPI is configured, real Google search results are fetched and
     * each result is classified by the AI pipeline (Claude LLM with heuristic
     * fallback). When SerpAPI is not configured the service falls back to a
     * simulated scan using hardcoded piracy domains so the app remains
     * functional in demo/offline mode.
     */
    @Transactional
    public List<PiracyReport> scanForPiracy(Long movieId, String additionalSearchQuery) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }

        Movie movie = movieOpt.get();
        String batchId = UUID.randomUUID().toString();

        if (serpApiService.isConfigured()) {
            logger.info("Running LIVE piracy scan via SerpAPI for '{}'", movie.getTitle());
            return scanWithSerpApi(movie, additionalSearchQuery, batchId);
        }

        logger.info("SerpAPI not configured — falling back to simulated piracy scan for '{}'", movie.getTitle());
        return simulatedScan(movie, additionalSearchQuery, batchId);
    }

    // ------------------------------------------------------------------
    // Real scan path: SerpAPI + AI classification
    // ------------------------------------------------------------------

    private List<PiracyReport> scanWithSerpApi(Movie movie, String additionalQuery, String batchId) {
        List<SerpApiService.SearchResult> searchResults =
                serpApiService.searchForPiracy(movie.getTitle(), additionalQuery);

        if (searchResults.isEmpty()) {
            logger.info("SerpAPI returned no results for '{}'", movie.getTitle());
            return new ArrayList<>();
        }

        String searchQuery = movie.getTitle() + (additionalQuery != null ? " " + additionalQuery : "");
        List<PiracyReport> reports = new ArrayList<>();

        for (SerpApiService.SearchResult sr : searchResults) {
            if (piracyReportRepository.existsByMovieAndWebsiteUrl(movie, sr.getLink())) {
                continue;
            }

            AiPiracyAnalysisService.AiAnalysisResult aiResult =
                    aiPiracyAnalysisService.analyze(sr.getLink(), sr.extractDomain(),
                                                     sr.getTitle(), sr.getSnippet());

            if (!aiResult.isPiracy()) {
                logger.debug("Classified as legitimate, skipping: {}", sr.getLink());
                continue;
            }

            PiracyReport report = new PiracyReport();
            report.setMovie(movie);
            report.setSearchQuery(searchQuery);
            report.setWebsiteUrl(sr.getLink());
            report.setWebsiteName(sr.extractDomain());
            report.setPageTitle(sr.getTitle());
            report.setDescription(sr.getSnippet());
            report.setContentType(aiResult.getContentType());
            report.setDetectionSource("SerpAPI + AI Classification");
            report.setRiskLevel(aiResult.getRiskLevel());
            report.setAiConfidenceScore(aiResult.getConfidenceScore());
            report.setAiAnalysisSummary(aiResult.getAnalysisSummary());
            report.setReportBatchId(batchId);
            report.setIsActive(true);
            report.setDetectedAt(LocalDateTime.now());

            reports.add(piracyReportRepository.save(report));
        }

        logger.info("Live piracy scan found {} threats out of {} search results for '{}'",
                reports.size(), searchResults.size(), movie.getTitle());
        return reports;
    }

    // ------------------------------------------------------------------
    // Simulated scan fallback (demo / offline mode)
    // ------------------------------------------------------------------

    private static final String[] SIMULATED_SITES = {
        "1337x.to", "piratebay.org", "yts.mx", "tamilrockers.ws",
        "movierulz.com", "filmyzilla.com", "mp4moviez.net", "khatrimaza.org"
    };

    private List<PiracyReport> simulatedScan(Movie movie, String additionalQuery, String batchId) {
        List<PiracyReport> reports = new ArrayList<>();
        Random random = new Random();

        String searchQuery = movie.getTitle();
        if (additionalQuery != null && !additionalQuery.isBlank()) {
            searchQuery += " " + additionalQuery;
        }

        int numReports = 5 + random.nextInt(11);

        for (int i = 0; i < numReports; i++) {
            String site = SIMULATED_SITES[random.nextInt(SIMULATED_SITES.length)];
            String url = "https://" + site + "/" + movie.getTitle().toLowerCase().replace(" ", "-")
                         + "-" + (2024 + random.nextInt(2)) + "-download";

            if (piracyReportRepository.existsByMovieAndWebsiteUrl(movie, url)) {
                continue;
            }

            String pageTitle = movie.getTitle() + " Full Movie Download HD";
            String description = "Found pirated content of " + movie.getTitle()
                                 + " available for illegal download/streaming on " + site;

            // BU-4: the simulated scan used to call the AI provider once per
            // simulated report (5-15 sequential AI calls, each up to 60s) —
            // the scan took minutes and the Vercel proxy timed out with a
            // 502. The data here is made up anyway, so AI classification
            // adds nothing: use fixed heuristic values and skip the provider
            // entirely. The REAL SerpAPI path still uses AI classification.
            AiPiracyAnalysisService.AiAnalysisResult aiResult =
                    new AiPiracyAnalysisService.AiAnalysisResult(
                            0.75, "DOWNLOAD", "HIGH",
                            "Simulated report: " + movie.getTitle()
                                    + " listed for download/streaming on " + site
                                    + ". No real search was run (SerpAPI not configured).");

            PiracyReport report = new PiracyReport();
            report.setMovie(movie);
            report.setSearchQuery(searchQuery);
            report.setWebsiteUrl(url);
            report.setWebsiteName(site);
            report.setPageTitle(pageTitle);
            report.setDescription(description);
            report.setContentType(aiResult.getContentType());
            report.setDetectionSource("Simulated Scan");
            report.setRiskLevel(aiResult.getRiskLevel());
            report.setAiConfidenceScore(aiResult.getConfidenceScore());
            report.setAiAnalysisSummary(aiResult.getAnalysisSummary());
            report.setReportBatchId(batchId);
            report.setIsActive(true);
            report.setDetectedAt(LocalDateTime.now());

            reports.add(piracyReportRepository.save(report));
        }

        return reports;
    }

    // ------------------------------------------------------------------
    // Query / statistics / export (unchanged)
    // ------------------------------------------------------------------

    public List<PiracyReport> getReportsForMovie(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }
        return piracyReportRepository.findByMovieOrderByDetectedAtDesc(movieOpt.get());
    }

    /**
     * Paginated reports for the B2B piracy detail page (avoids loading thousands of rows into the DOM).
     */
    public Page<PiracyReport> getReportsPageForMovie(Long movieId, int page, int pageSize) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return Page.empty();
        }
        return piracyReportRepository.findByMovieOrderByDetectedAtDesc(
                movieOpt.get(), PageRequest.of(page, pageSize));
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

        List<Object[]> byContentType = piracyReportRepository.countByContentTypeForMovie(movie);
        Map<String, Long> contentTypeMap = new LinkedHashMap<>();
        for (Object[] row : byContentType) {
            if (row == null || row.length < 2) {
                continue;
            }
            String key = row[0] != null ? String.valueOf(row[0]) : "Unknown";
            long n = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
            contentTypeMap.put(key, n);
        }
        stats.put("byContentType", contentTypeMap);

        List<Object[]> byRiskLevel = piracyReportRepository.countByRiskLevelForMovie(movie);
        Map<String, Long> riskLevelMap = new LinkedHashMap<>();
        for (Object[] row : byRiskLevel) {
            if (row == null || row.length < 2) {
                continue;
            }
            String key = row[0] != null ? String.valueOf(row[0]) : "Unknown";
            long n = row[1] instanceof Number ? ((Number) row[1]).longValue() : 0L;
            riskLevelMap.put(key, n);
        }
        stats.put("byRiskLevel", riskLevelMap);

        return stats;
    }

    public byte[] generateExcelReport(Long movieId) throws IOException {
        List<PiracyReport> reports = getReportsForMovie(movieId);

        try (Workbook workbook = new XSSFWorkbook()) {
            Sheet sheet = workbook.createSheet("Piracy Report");

            CellStyle headerStyle = workbook.createCellStyle();
            Font headerFont = workbook.createFont();
            headerFont.setBold(true);
            headerStyle.setFont(headerFont);
            headerStyle.setFillForegroundColor(IndexedColors.LIGHT_BLUE.getIndex());
            headerStyle.setFillPattern(FillPatternType.SOLID_FOREGROUND);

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

            for (int i = 0; i < headers.length; i++) {
                sheet.autoSizeColumn(i);
            }

            Sheet summarySheet = workbook.createSheet("Summary");
            Map<String, Object> stats = getReportsForMovie(movieId).isEmpty()
                ? new HashMap<>() : getPiracyStatistics(movieId);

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
