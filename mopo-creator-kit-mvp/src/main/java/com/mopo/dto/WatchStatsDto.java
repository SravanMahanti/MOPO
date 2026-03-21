package com.mopo.dto;

import java.util.List;
import java.util.Map;

public class WatchStatsDto {
    private long totalMovies;
    private long totalMinutes;
    private long totalHours;
    private Map<String, Integer> genreBreakdown;
    private int currentStreak;
    private int longestStreak;
    private String favoriteDecade;
    private List<String> topDirectors;

    public WatchStatsDto() {
    }

    public WatchStatsDto(long totalMovies, long totalMinutes, long totalHours,
                         Map<String, Integer> genreBreakdown, int currentStreak,
                         int longestStreak, String favoriteDecade, List<String> topDirectors) {
        this.totalMovies = totalMovies;
        this.totalMinutes = totalMinutes;
        this.totalHours = totalHours;
        this.genreBreakdown = genreBreakdown;
        this.currentStreak = currentStreak;
        this.longestStreak = longestStreak;
        this.favoriteDecade = favoriteDecade;
        this.topDirectors = topDirectors;
    }

    public long getTotalMovies() {
        return totalMovies;
    }

    public void setTotalMovies(long totalMovies) {
        this.totalMovies = totalMovies;
    }

    public long getTotalMinutes() {
        return totalMinutes;
    }

    public void setTotalMinutes(long totalMinutes) {
        this.totalMinutes = totalMinutes;
    }

    public long getTotalHours() {
        return totalHours;
    }

    public void setTotalHours(long totalHours) {
        this.totalHours = totalHours;
    }

    public Map<String, Integer> getGenreBreakdown() {
        return genreBreakdown;
    }

    public void setGenreBreakdown(Map<String, Integer> genreBreakdown) {
        this.genreBreakdown = genreBreakdown;
    }

    public int getCurrentStreak() {
        return currentStreak;
    }

    public void setCurrentStreak(int currentStreak) {
        this.currentStreak = currentStreak;
    }

    public int getLongestStreak() {
        return longestStreak;
    }

    public void setLongestStreak(int longestStreak) {
        this.longestStreak = longestStreak;
    }

    public String getFavoriteDecade() {
        return favoriteDecade;
    }

    public void setFavoriteDecade(String favoriteDecade) {
        this.favoriteDecade = favoriteDecade;
    }

    public List<String> getTopDirectors() {
        return topDirectors;
    }

    public void setTopDirectors(List<String> topDirectors) {
        this.topDirectors = topDirectors;
    }
}
