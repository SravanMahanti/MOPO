package com.mopo.service;

import com.mopo.dto.WatchStatsDto;
import com.mopo.entity.Movie;
import com.mopo.entity.WatchLog;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.WatchLogRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class WatchStatsService {

    private static final Logger log = LoggerFactory.getLogger(WatchStatsService.class);

    @Autowired
    private WatchLogRepository watchLogRepository;

    @Autowired
    private MovieRepository movieRepository;

    /**
     * Log a movie as watched for a user.
     */
    public void logWatch(Long userId, Long movieId) {
        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new IllegalArgumentException("Movie not found: " + movieId));

        WatchLog watchLog = new WatchLog(userId, movieId, LocalDateTime.now(), movie.getRuntimeMinutes());
        watchLogRepository.save(watchLog);

        log.debug("Logged watch for user {} and movie {}", userId, movieId);
    }

    /**
     * Get comprehensive watch statistics for a user.
     */
    public WatchStatsDto getStats(Long userId) {
        List<WatchLog> allLogs = watchLogRepository.findByUserIdOrderByWatchedAtDesc(userId);

        long totalMovies = allLogs.size();
        long totalMinutes = calculateTotalMinutes(allLogs);
        long totalHours = totalMinutes / 60;

        Map<String, Integer> genreBreakdown = calculateGenreBreakdown(allLogs);
        int currentStreak = calculateCurrentStreak(allLogs);
        int longestStreak = calculateLongestStreak(allLogs);
        String favoriteDecade = calculateFavoriteDecade(allLogs);
        List<String> topDirectors = calculateTopDirectors(allLogs);

        return new WatchStatsDto(totalMovies, totalMinutes, totalHours, genreBreakdown,
                currentStreak, longestStreak, favoriteDecade, topDirectors);
    }

    /**
     * Calculate total minutes watched.
     */
    private long calculateTotalMinutes(List<WatchLog> logs) {
        return logs.stream()
                .mapToLong(log -> log.getRuntimeMinutes() != null ? log.getRuntimeMinutes() : 0)
                .sum();
    }

    /**
     * Calculate genre breakdown (count of movies by genre).
     */
    private Map<String, Integer> calculateGenreBreakdown(List<WatchLog> logs) {
        Map<String, Integer> breakdown = new HashMap<>();

        for (WatchLog log : logs) {
            Movie movie = movieRepository.findById(log.getMovieId()).orElse(null);
            if (movie != null && movie.getGenre() != null) {
                String[] genres = movie.getGenre().split(",");
                for (String genre : genres) {
                    String trimmed = genre.trim();
                    breakdown.put(trimmed, breakdown.getOrDefault(trimmed, 0) + 1);
                }
            }
        }

        return breakdown;
    }

    /**
     * Calculate current watch streak (consecutive days with at least one movie watched).
     */
    private int calculateCurrentStreak(List<WatchLog> logs) {
        if (logs.isEmpty()) {
            return 0;
        }

        // Sort by watched date descending
        List<LocalDate> watchedDates = logs.stream()
                .map(log -> log.getWatchedAt().toLocalDate())
                .distinct()
                .sorted(Comparator.reverseOrder())
                .collect(Collectors.toList());

        int streak = 1;
        LocalDate current = LocalDate.now();

        // Check if watched today or yesterday (to account for timezone)
        if (!watchedDates.isEmpty() && watchedDates.get(0).plusDays(1).isBefore(current)) {
            return 0; // No active streak
        }

        for (int i = 0; i < watchedDates.size() - 1; i++) {
            if (ChronoUnit.DAYS.between(watchedDates.get(i + 1), watchedDates.get(i)) == 1) {
                streak++;
            } else {
                break;
            }
        }

        return streak;
    }

    /**
     * Calculate longest watch streak (consecutive days with at least one movie watched).
     */
    private int calculateLongestStreak(List<WatchLog> logs) {
        if (logs.isEmpty()) {
            return 0;
        }

        List<LocalDate> watchedDates = logs.stream()
                .map(log -> log.getWatchedAt().toLocalDate())
                .distinct()
                .sorted()
                .collect(Collectors.toList());

        int maxStreak = 1;
        int currentStreak = 1;

        for (int i = 0; i < watchedDates.size() - 1; i++) {
            if (ChronoUnit.DAYS.between(watchedDates.get(i), watchedDates.get(i + 1)) == 1) {
                currentStreak++;
            } else {
                maxStreak = Math.max(maxStreak, currentStreak);
                currentStreak = 1;
            }
        }

        return Math.max(maxStreak, currentStreak);
    }

    /**
     * Calculate favorite decade based on release dates.
     */
    private String calculateFavoriteDecade(List<WatchLog> logs) {
        Map<String, Integer> decadeCounts = new HashMap<>();

        for (WatchLog log : logs) {
            Movie movie = movieRepository.findById(log.getMovieId()).orElse(null);
            if (movie != null && movie.getReleaseDate() != null) {
                int year = movie.getReleaseDate().getYear();
                String decade = (year / 10) * 10 + "s";
                decadeCounts.put(decade, decadeCounts.getOrDefault(decade, 0) + 1);
            }
        }

        return decadeCounts.entrySet().stream()
                .max(Map.Entry.comparingByValue())
                .map(Map.Entry::getKey)
                .orElse("Unknown");
    }

    /**
     * Get top 5 directors by count of movies watched.
     */
    private List<String> calculateTopDirectors(List<WatchLog> logs) {
        Map<String, Integer> directorCounts = new HashMap<>();

        for (WatchLog log : logs) {
            Movie movie = movieRepository.findById(log.getMovieId()).orElse(null);
            if (movie != null && movie.getDirector() != null && !movie.getDirector().isEmpty()) {
                directorCounts.put(movie.getDirector(), directorCounts.getOrDefault(movie.getDirector(), 0) + 1);
            }
        }

        return directorCounts.entrySet().stream()
                .sorted((a, b) -> b.getValue().compareTo(a.getValue()))
                .limit(5)
                .map(Map.Entry::getKey)
                .collect(Collectors.toList());
    }
}
