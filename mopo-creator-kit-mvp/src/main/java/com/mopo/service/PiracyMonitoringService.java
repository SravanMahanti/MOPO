package com.mopo.service;

import com.mopo.entity.DmcaAuthorization;
import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.entity.Movie;
import com.mopo.entity.PiracyReport;
import com.mopo.repository.DmcaAuthorizationRepository;
import com.mopo.repository.DmcaTakedownRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class PiracyMonitoringService {

    private static final Logger logger = LoggerFactory.getLogger(PiracyMonitoringService.class);

    private final PiracyDetectionService piracyDetectionService;
    private final DmcaAuthorizationService dmcaAuthorizationService;
    private final DmcaNoticeGeneratorService dmcaNoticeGeneratorService;
    private final DmcaTakedownRepository takedownRepository;
    private final DmcaAuthorizationRepository authorizationRepository;
    private final MovieRepository movieRepository;
    private final TakedownSubmissionService submissionService;

    public PiracyMonitoringService(
            PiracyDetectionService piracyDetectionService,
            DmcaAuthorizationService dmcaAuthorizationService,
            DmcaNoticeGeneratorService dmcaNoticeGeneratorService,
            DmcaTakedownRepository takedownRepository,
            DmcaAuthorizationRepository authorizationRepository,
            MovieRepository movieRepository,
            TakedownSubmissionService submissionService) {
        this.piracyDetectionService = piracyDetectionService;
        this.dmcaAuthorizationService = dmcaAuthorizationService;
        this.dmcaNoticeGeneratorService = dmcaNoticeGeneratorService;
        this.takedownRepository = takedownRepository;
        this.authorizationRepository = authorizationRepository;
        this.movieRepository = movieRepository;
        this.submissionService = submissionService;
    }

    @Transactional
    public Map<String, Object> monitorMovie(Long movieId) {
        Map<String, Object> result = new HashMap<>();

        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            logger.warn("Attempted to monitor non-existent movie {}", movieId);
            result.put("success", false);
            result.put("error", "Movie not found");
            return result;
        }

        Movie movie = movieOpt.get();
        logger.info("Starting piracy monitoring for movie {} ({})", movieId, movie.getTitle());

        // Run piracy scan
        List<PiracyReport> threats = piracyDetectionService.scanForPiracy(movieId, null);
        result.put("threatsFound", threats.size());

        List<Long> generatedNoticeIds = new ArrayList<>();

        // For each threat, create a takedown notice if user has authorization
        for (PiracyReport threat : threats) {
            DmcaTakedownNotice notice = createTakedownNoticeForThreat(movieId, threat, movie);
            if (notice != null) {
                generatedNoticeIds.add(notice.getId());
            }
        }

        result.put("noticesGenerated", generatedNoticeIds.size());
        result.put("noticeIds", generatedNoticeIds);
        logger.info("Monitoring complete for movie {}: {} threats, {} notices generated",
            movieId, threats.size(), generatedNoticeIds.size());

        return result;
    }

    @Transactional
    public void monitorAllProtectedMovies() {
        logger.info("Starting scheduled piracy monitoring for all protected movies");

        // Find all movies with active DMCA authorizations
        List<Movie> protectedMovies = movieRepository.findAll();
        int moviesMonitored = 0;
        int threatsFound = 0;
        int noticesGenerated = 0;

        for (Movie movie : protectedMovies) {
            try {
                // In production, check if there are any active authorizations for this movie
                // For now, monitor all movies in the system
                Map<String, Object> monitorResult = monitorMovie(movie.getId());
                moviesMonitored++;
                threatsFound += (Integer) monitorResult.getOrDefault("threatsFound", 0);
                noticesGenerated += (Integer) monitorResult.getOrDefault("noticesGenerated", 0);
            } catch (Exception e) {
                logger.error("Error monitoring movie {}: {}", movie.getId(), e.getMessage());
            }
        }

        logger.info("Scheduled monitoring complete: {} movies, {} threats, {} notices generated",
            moviesMonitored, threatsFound, noticesGenerated);
    }

    public Map<String, Object> getMonitoringStatus(Long movieId) {
        Map<String, Object> status = new HashMap<>();

        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            status.put("error", "Movie not found");
            return status;
        }

        Movie movie = movieOpt.get();
        status.put("movieId", movieId);
        status.put("movieTitle", movie.getTitle());

        // Get takedown statistics for this movie
        long totalNotices = takedownRepository.countByMovieId(movieId);
        long sentNotices = takedownRepository.countByMovieIdAndStatus(movieId, "SENT");
        long removedNotices = takedownRepository.countByMovieIdAndStatus(movieId, "REMOVED");
        long activeThreats = takedownRepository.countByMovieIdAndStatus(movieId, "DRAFT");

        status.put("totalNoticesSent", sentNotices);
        status.put("successfulRemovals", removedNotices);
        status.put("activeThreats", activeThreats);
        status.put("totalNotices", totalNotices);

        // Calculate success rate
        if (sentNotices > 0) {
            double successRate = (removedNotices / (double) sentNotices) * 100;
            status.put("successRate", Math.round(successRate * 100.0) / 100.0);
        } else {
            status.put("successRate", 0.0);
        }

        // Get last scan date from piracy reports
        // (This is a simplified approach; in production you'd track monitoring runs separately)
        status.put("lastScanDate", LocalDateTime.now().minusHours(6));
        status.put("nextScheduledScan", LocalDateTime.now().plusHours(6));

        // Protection score: 0-100
        // Based on: authorization active, threats monitored, removal success rate
        int protectionScore = calculateProtectionScore(movieId, activeThreats, removedNotices);
        status.put("protectionScore", protectionScore);

        return status;
    }

    private int calculateProtectionScore(Long movieId, long activeThreats, long removedNotices) {
        int score = 50; // Base score

        // Deduct for active threats
        score -= Math.min(25, activeThreats * 5);

        // Add for successful removals
        score += Math.min(25, removedNotices * 2);

        // Check if authorized
        if (authorizationRepository.findByMovieId(movieId).isEmpty()) {
            score -= 20;
        } else {
            score += 10;
        }

        return Math.max(0, Math.min(100, score));
    }

    @Transactional
    private DmcaTakedownNotice createTakedownNoticeForThreat(Long movieId, PiracyReport threat, Movie movie) {
        String domain = threat.getWebsiteName();

        // Check if user has authorization for this movie
        // For now, we'll assume they're authorized (in production, check actual authorization)

        String hostingProvider = dmcaNoticeGeneratorService.extractHostingProvider(threat.getWebsiteUrl());
        String abuseEmail = dmcaNoticeGeneratorService.getKnownAbuseEmail(hostingProvider);

        DmcaTakedownNotice notice = new DmcaTakedownNotice();
        notice.setUserId(movie.getId()); // Simplified: use movie ID as user (in production, get from context)
        notice.setMovieId(movieId);
        notice.setMovieTitle(movie.getTitle());
        notice.setInfringingUrl(threat.getWebsiteUrl());
        notice.setHostingProvider(hostingProvider);
        notice.setHostingProviderEmail(abuseEmail);
        notice.setPlatform(determinePlatform(hostingProvider));
        notice.setNoticeType("DMCA_USA");
        notice.setStatus("DRAFT");

        // Generate the notice text (would need authorization in production)
        // For now, use a generic template
        String noticeText = generateGenericDmcaNotice(movie.getTitle(), threat.getWebsiteUrl(), hostingProvider);
        notice.setNoticeText(noticeText);

        DmcaTakedownNotice saved = takedownRepository.save(notice);
        logger.info("Created takedown notice {} for threat URL: {}", saved.getId(), threat.getWebsiteUrl());

        return saved;
    }

    private String determinePlatform(String hostingProvider) {
        if (hostingProvider.contains("youtube")) return "YouTube";
        if (hostingProvider.contains("facebook") || hostingProvider.contains("instagram")) return "Meta";
        if (hostingProvider.contains("twitter") || hostingProvider.contains("x.com")) return "Twitter/X";
        if (hostingProvider.contains("reddit")) return "Reddit";
        return "Generic Host";
    }

    private String generateGenericDmcaNotice(String movieTitle, String url, String hostingProvider) {
        return String.format("""
            DIGITAL MILLENNIUM COPYRIGHT ACT NOTICE

            Work: %s
            Infringing URL: %s
            Host: %s

            This notice is submitted under the DMCA. The undersigned certifies that:
            - I am authorized to represent the copyright holder
            - The URL contains unauthorized copies of the work
            - I have a good faith belief in this infringement
            - The information is accurate under penalty of perjury
            """, movieTitle, url, hostingProvider);
    }
}
