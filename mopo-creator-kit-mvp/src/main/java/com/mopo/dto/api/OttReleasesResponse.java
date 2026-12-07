package com.mopo.dto.api;

import com.fasterxml.jackson.annotation.JsonInclude;
import java.time.LocalDate;
import java.util.List;

/**
 * The weekly OTT releases response: the current week (Monday–Sunday,
 * Asia/Kolkata) grouped by platform, plus "still new" (previous 21 days)
 * and "coming soon" (next 30 days). {@code tmdbLive} says whether the
 * live TMDB discover merge ran — when false the list is the curated
 * seed only, and the page says so honestly instead of pretending to be
 * complete.
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
public class OttReleasesResponse {
    private LocalDate weekStart;
    private LocalDate weekEnd;
    private int totalThisWeek;
    private List<PlatformGroup> thisWeek;
    private List<PlatformGroup> stillNew;
    private List<PlatformGroup> comingSoon;
    private boolean tmdbLive;
    private int tmdbTitlesFound;
    private String sourcesNote;

    public static class PlatformGroup {
        private String platform;
        private List<OttReleaseDto> titles;

        public PlatformGroup() {
        }

        public PlatformGroup(String platform, List<OttReleaseDto> titles) {
            this.platform = platform;
            this.titles = titles;
        }

        public String getPlatform() { return platform; }
        public void setPlatform(String platform) { this.platform = platform; }
        public List<OttReleaseDto> getTitles() { return titles; }
        public void setTitles(List<OttReleaseDto> titles) { this.titles = titles; }
    }

    public LocalDate getWeekStart() { return weekStart; }
    public void setWeekStart(LocalDate weekStart) { this.weekStart = weekStart; }
    public LocalDate getWeekEnd() { return weekEnd; }
    public void setWeekEnd(LocalDate weekEnd) { this.weekEnd = weekEnd; }
    public int getTotalThisWeek() { return totalThisWeek; }
    public void setTotalThisWeek(int totalThisWeek) { this.totalThisWeek = totalThisWeek; }
    public List<PlatformGroup> getThisWeek() { return thisWeek; }
    public void setThisWeek(List<PlatformGroup> thisWeek) { this.thisWeek = thisWeek; }
    public List<PlatformGroup> getStillNew() { return stillNew; }
    public void setStillNew(List<PlatformGroup> stillNew) { this.stillNew = stillNew; }
    public List<PlatformGroup> getComingSoon() { return comingSoon; }
    public void setComingSoon(List<PlatformGroup> comingSoon) { this.comingSoon = comingSoon; }
    public boolean isTmdbLive() { return tmdbLive; }
    public void setTmdbLive(boolean tmdbLive) { this.tmdbLive = tmdbLive; }
    public int getTmdbTitlesFound() { return tmdbTitlesFound; }
    public void setTmdbTitlesFound(int tmdbTitlesFound) { this.tmdbTitlesFound = tmdbTitlesFound; }
    public String getSourcesNote() { return sourcesNote; }
    public void setSourcesNote(String sourcesNote) { this.sourcesNote = sourcesNote; }
}
