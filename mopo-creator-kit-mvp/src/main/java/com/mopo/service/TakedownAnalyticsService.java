package com.mopo.service;

import com.mopo.entity.DmcaTakedownNotice;
import com.mopo.repository.DmcaTakedownRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class TakedownAnalyticsService {

    private static final Logger logger = LoggerFactory.getLogger(TakedownAnalyticsService.class);

    private final DmcaTakedownRepository takedownRepository;

    public TakedownAnalyticsService(DmcaTakedownRepository takedownRepository) {
        this.takedownRepository = takedownRepository;
    }

    public Map<String, Object> getDashboardStats(Long userId) {
        Map<String, Object> stats = new HashMap<>();

        // Get all notices for user
        List<DmcaTakedownNotice> allNotices = takedownRepository.findByUserId(userId);
        stats.put("totalNoticesSent", allNotices.stream()
            .filter(n -> n.getSentAt() != null).count());

        long removedCount = allNotices.stream()
            .filter(n -> "REMOVED".equals(n.getStatus())).count();
        stats.put("successfulRemovals", removedCount);

        long pendingCount = allNotices.stream()
            .filter(n -> "SENT".equals(n.getStatus()) && n.getRemovedAt() == null).count();
        stats.put("pendingNotices", pendingCount);

        long failedCount = allNotices.stream()
            .filter(n -> "FAILED".equals(n.getStatus())).count();
        stats.put("failedNotices", failedCount);

        // Calculate average removal time
        double avgRemovalTime = calculateAverageRemovalTime(allNotices);
        stats.put("averageRemovalTimeHours", Math.round(avgRemovalTime * 100.0) / 100.0);

        // Success rate
        long sentCount = allNotices.stream()
            .filter(n -> n.getSentAt() != null).count();
        double successRate = sentCount > 0 ? (removedCount / (double) sentCount) * 100 : 0;
        stats.put("successRate", Math.round(successRate * 100.0) / 100.0);

        // Group by platform
        Map<String, Long> platformCounts = allNotices.stream()
            .filter(n -> n.getPlatform() != null)
            .collect(Collectors.groupingBy(DmcaTakedownNotice::getPlatform, Collectors.counting()));
        stats.put("threatsByPlatform", platformCounts);

        // Removal trend (monthly)
        List<Map<String, Object>> removalTrend = calculateRemovalTrend(allNotices);
        stats.put("removalTrend", removalTrend);

        // Top infringing sites
        List<Map<String, Object>> topSites = getTopInfringingSites(allNotices, 10);
        stats.put("topInfringSites", topSites);

        return stats;
    }

    public Map<String, Object> getMovieProtectionStatus(Long movieId) {
        Map<String, Object> status = new HashMap<>();

        List<DmcaTakedownNotice> movieNotices = takedownRepository.findByMovieId(movieId);

        boolean isMonitored = !movieNotices.isEmpty();
        status.put("isMonitored", isMonitored);

        // This would need to check actual authorization in production
        status.put("hasAuthorization", isMonitored);

        long activeThreats = movieNotices.stream()
            .filter(n -> "DRAFT".equals(n.getStatus())).count();
        status.put("activeThreats", activeThreats);

        long removedThreats = movieNotices.stream()
            .filter(n -> "REMOVED".equals(n.getStatus())).count();
        status.put("removedThreats", removedThreats);

        // Protection score: 0-100
        int protectionScore = calculateProtectionScore(movieNotices);
        status.put("protectionScore", protectionScore);

        // Last scan date
        Optional<LocalDateTime> lastScan = movieNotices.stream()
            .map(DmcaTakedownNotice::getCreatedAt)
            .max(LocalDateTime::compareTo);
        status.put("lastScanDate", lastScan.orElse(null));

        // Next scheduled scan (6 hours from last scan)
        if (lastScan.isPresent()) {
            status.put("nextScheduledScan", lastScan.get().plusHours(6));
        } else {
            status.put("nextScheduledScan", LocalDateTime.now().plusHours(6));
        }

        return status;
    }

    private double calculateAverageRemovalTime(List<DmcaTakedownNotice> notices) {
        List<DmcaTakedownNotice> removed = notices.stream()
            .filter(n -> n.getRemovedAt() != null && n.getSentAt() != null)
            .toList();

        if (removed.isEmpty()) {
            return 0;
        }

        double totalHours = 0;
        for (DmcaTakedownNotice notice : removed) {
            long hours = ChronoUnit.HOURS.between(notice.getSentAt(), notice.getRemovedAt());
            totalHours += hours;
        }

        return totalHours / removed.size();
    }

    private List<Map<String, Object>> calculateRemovalTrend(List<DmcaTakedownNotice> notices) {
        List<Map<String, Object>> trend = new ArrayList<>();

        // Group by month
        Map<String, Long> monthlyRemovals = new HashMap<>();

        for (DmcaTakedownNotice notice : notices) {
            if (notice.getRemovedAt() != null) {
                String monthKey = notice.getRemovedAt().getYear() + "-" +
                    String.format("%02d", notice.getRemovedAt().getMonthValue());
                monthlyRemovals.put(monthKey, monthlyRemovals.getOrDefault(monthKey, 0L) + 1);
            }
        }

        // Sort by month
        monthlyRemovals.entrySet().stream()
            .sorted(Map.Entry.comparingByKey())
            .forEach(entry -> {
                Map<String, Object> point = new HashMap<>();
                point.put("month", entry.getKey());
                point.put("removals", entry.getValue());
                trend.add(point);
            });

        return trend;
    }

    private List<Map<String, Object>> getTopInfringingSites(List<DmcaTakedownNotice> notices, int limit) {
        Map<String, Long> siteCounts = notices.stream()
            .filter(n -> n.getHostingProvider() != null)
            .collect(Collectors.groupingBy(DmcaTakedownNotice::getHostingProvider, Collectors.counting()));

        return siteCounts.entrySet().stream()
            .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
            .limit(limit)
            .map(entry -> {
                Map<String, Object> siteInfo = new HashMap<>();
                siteInfo.put("domain", entry.getKey());
                siteInfo.put("count", entry.getValue());
                return siteInfo;
            })
            .collect(Collectors.toList());
    }

    private int calculateProtectionScore(List<DmcaTakedownNotice> movieNotices) {
        if (movieNotices.isEmpty()) {
            return 0;
        }

        int score = 50; // Base score

        long activeThreats = movieNotices.stream()
            .filter(n -> "DRAFT".equals(n.getStatus())).count();
        long removedThreats = movieNotices.stream()
            .filter(n -> "REMOVED".equals(n.getStatus())).count();

        // Deduct for active threats
        score -= Math.min(25, activeThreats * 5);

        // Add for successful removals
        score += Math.min(25, removedThreats * 2);

        return Math.max(0, Math.min(100, score));
    }
}
