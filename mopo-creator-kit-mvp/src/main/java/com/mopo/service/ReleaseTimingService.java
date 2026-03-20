package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.*;
import java.util.stream.Collectors;

/**
 * AI-powered release timing optimizer that recommends optimal release windows for films.
 * Considers: competing releases, seasonal trends, regional holidays, and historical box office patterns.
 */
@Service
public class ReleaseTimingService {

    private static final Logger log = LoggerFactory.getLogger(ReleaseTimingService.class);

    private static final String SYSTEM_PROMPT = """
        You are an expert film distribution strategist with deep knowledge of global box office patterns,
        seasonal trends, and competitive release calendars. Your role is to recommend optimal release windows
        for movies based on genre, region, historical patterns, and competing releases.

        Respond ONLY with a JSON object (no markdown fences, no commentary) with these fields:
        {
          "recommendedDates": [
            {
              "date": "YYYY-MM-DD",
              "score": 0.0-1.0,
              "reasoning": "brief explanation"
            }
          ],
          "avoidDates": [
            {
              "date": "YYYY-MM-DD",
              "reason": "brief explanation"
            }
          ],
          "competingReleases": [
            {
              "title": "movie title",
              "date": "YYYY-MM-DD",
              "genre": "genre",
              "riskLevel": "HIGH|MEDIUM|LOW"
            }
          ],
          "seasonalInsight": "detailed paragraph about seasonal trends for this genre in this region"
        }

        Guidelines:
        - Summer (May-Aug): blockbusters, action, superhero films
        - Holiday (Nov-Dec): family films, awards contenders
        - Awards season (Oct-Dec): dramas, thrillers
        - January-March: indie films, international releases
        - Easter/Spring: family films, romantic comedies
        - Consider regional holidays and cultural events
        """;

    private final AiProviderService aiProviderService;
    private final MovieRepository movieRepository;
    private final ObjectMapper objectMapper;

    public ReleaseTimingService(AiProviderService aiProviderService,
                                MovieRepository movieRepository,
                                ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.movieRepository = movieRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Analyze release timing and recommend optimal windows.
     *
     * @param movieTitle title of the movie
     * @param genre movie genre
     * @param targetRegion region (US, EU, ASIA, GLOBAL, etc.)
     * @param preferredMonth preferred month (1-12)
     * @return analysis result with recommendations
     */
    public ReleaseTimingResult analyzeReleaseTiming(String movieTitle, String genre,
                                                   String targetRegion, Integer preferredMonth) {
        ReleaseTimingResult aiResult = tryAiAnalysis(movieTitle, genre, targetRegion, preferredMonth);
        if (aiResult != null) {
            return aiResult;
        }

        return heuristicAnalysis(movieTitle, genre, targetRegion, preferredMonth);
    }

    /**
     * Try AI-powered analysis first.
     */
    private ReleaseTimingResult tryAiAnalysis(String movieTitle, String genre,
                                              String targetRegion, Integer preferredMonth) {
        try {
            String userMessage = buildUserMessage(movieTitle, genre, targetRegion, preferredMonth);
            Optional<String> response = aiProviderService.sendMessage(SYSTEM_PROMPT, userMessage);

            if (response.isEmpty()) {
                return null;
            }

            return parseAiResponse(response.get());
        } catch (Exception e) {
            log.warn("AI analysis failed for release timing: {}", e.getMessage());
            return null;
        }
    }

    private String buildUserMessage(String movieTitle, String genre, String targetRegion, Integer preferredMonth) {
        List<Movie> competingMovies = findCompetingMovies(genre, targetRegion, preferredMonth);

        StringBuilder sb = new StringBuilder();
        sb.append("Recommend optimal release timing for this film:\n\n");
        sb.append("Movie Title: ").append(movieTitle).append("\n");
        sb.append("Genre: ").append(genre).append("\n");
        sb.append("Target Region: ").append(targetRegion).append("\n");
        sb.append("Preferred Month: ").append(preferredMonth).append("\n\n");

        if (!competingMovies.isEmpty()) {
            sb.append("Competing releases in similar genres around preferred timeframe:\n");
            competingMovies.forEach(m -> {
                if (m.getReleaseDate() != null) {
                    sb.append("- ").append(m.getTitle()).append(" (").append(m.getGenre())
                      .append(") releasing ").append(m.getReleaseDate()).append("\n");
                }
            });
            sb.append("\n");
        }

        sb.append("Consider seasonal patterns, holidays, and box office competition.\n");
        sb.append("Provide 3-5 recommended date windows with confidence scores.\n");

        return sb.toString();
    }

    private List<Movie> findCompetingMovies(String genre, String targetRegion, Integer preferredMonth) {
        List<Movie> allMovies = movieRepository.findAll();
        return allMovies.stream()
            .filter(m -> m.getGenre() != null && m.getGenre().equalsIgnoreCase(genre))
            .filter(m -> m.getReleaseDate() != null)
            .filter(m -> {
                int movieMonth = m.getReleaseDate().getMonthValue();
                int minMonth = preferredMonth - 2;
                int maxMonth = preferredMonth + 2;
                return movieMonth >= minMonth && movieMonth <= maxMonth ||
                       (minMonth < 1 && movieMonth >= minMonth + 12) ||
                       (maxMonth > 12 && movieMonth <= maxMonth - 12);
            })
            .sorted(Comparator.comparing(Movie::getReleaseDate))
            .limit(10)
            .collect(Collectors.toList());
    }

    private ReleaseTimingResult parseAiResponse(String raw) {
        try {
            String cleaned = raw.strip();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceAll("^```[a-z]*\\s*", "").replaceAll("```\\s*$", "").strip();
            }

            JsonNode node = objectMapper.readTree(cleaned);

            List<RecommendedDate> recommendedDates = new ArrayList<>();
            node.path("recommendedDates").forEach(item ->
                recommendedDates.add(new RecommendedDate(
                    item.path("date").asText(),
                    item.path("score").asDouble(0.75),
                    item.path("reasoning").asText("")
                ))
            );

            List<AvoidDate> avoidDates = new ArrayList<>();
            node.path("avoidDates").forEach(item ->
                avoidDates.add(new AvoidDate(
                    item.path("date").asText(),
                    item.path("reason").asText("")
                ))
            );

            List<CompetingRelease> competing = new ArrayList<>();
            node.path("competingReleases").forEach(item ->
                competing.add(new CompetingRelease(
                    item.path("title").asText(),
                    item.path("date").asText(),
                    item.path("genre").asText(""),
                    item.path("riskLevel").asText("MEDIUM")
                ))
            );

            String seasonalInsight = node.path("seasonalInsight").asText("");

            return new ReleaseTimingResult(recommendedDates, avoidDates, competing, seasonalInsight);
        } catch (Exception e) {
            log.warn("Failed to parse AI release timing response: {}", e.getMessage());
            return null;
        }
    }

    /**
     * Fallback heuristic analysis when AI is unavailable.
     */
    private ReleaseTimingResult heuristicAnalysis(String movieTitle, String genre,
                                                  String targetRegion, Integer preferredMonth) {
        List<RecommendedDate> recommended = new ArrayList<>();
        List<AvoidDate> avoid = new ArrayList<>();

        // Genre-based seasonal recommendations
        if ("ACTION".equalsIgnoreCase(genre) || "SUPERHERO".equalsIgnoreCase(genre)) {
            // Summer blockbusters
            recommended.add(new RecommendedDate("05-15", 0.95, "Prime summer blockbuster window"));
            recommended.add(new RecommendedDate("07-01", 0.92, "Mid-summer peak"));
            avoid.add(new AvoidDate("12-01", "Holiday season dominated by family films"));
        } else if ("FAMILY".equalsIgnoreCase(genre)) {
            recommended.add(new RecommendedDate("11-15", 0.94, "Thanksgiving family viewing period"));
            recommended.add(new RecommendedDate("12-15", 0.93, "Christmas holidays"));
            recommended.add(new RecommendedDate("03-15", 0.85, "Spring break families"));
            avoid.add(new AvoidDate("08-01", "Late summer, back-to-school focus"));
        } else if ("DRAMA".equalsIgnoreCase(genre) || "THRILLER".equalsIgnoreCase(genre)) {
            recommended.add(new RecommendedDate("10-01", 0.93, "Awards season ramp-up"));
            recommended.add(new RecommendedDate("11-01", 0.92, "Holiday awards consideration"));
            avoid.add(new AvoidDate("05-01", "Summer blockbuster dominance"));
        } else if ("COMEDY".equalsIgnoreCase(genre) || "ROMANTIC".equalsIgnoreCase(genre)) {
            recommended.add(new RecommendedDate("02-01", 0.90, "Valentine's Day romantic season"));
            recommended.add(new RecommendedDate("03-15", 0.85, "Spring break"));
            recommended.add(new RecommendedDate("07-04", 0.82, "Summer fun period"));
            avoid.add(new AvoidDate("10-01", "Awards season drama focus"));
        } else {
            // Default recommendations
            recommended.add(new RecommendedDate("03-15", 0.80, "Spring window"));
            recommended.add(new RecommendedDate("06-15", 0.78, "Summer season"));
            recommended.add(new RecommendedDate("10-15", 0.82, "Fall awards consideration"));
        }

        List<CompetingRelease> competing = findCompetingMovies(genre, targetRegion, preferredMonth)
            .stream()
            .map(m -> new CompetingRelease(
                m.getTitle(),
                m.getReleaseDate().toString(),
                m.getGenre(),
                "MEDIUM"
            ))
            .collect(Collectors.toList());

        String seasonalInsight = generateSeasonalInsight(genre, targetRegion);

        return new ReleaseTimingResult(recommended, avoid, competing, seasonalInsight);
    }

    private String generateSeasonalInsight(String genre, String targetRegion) {
        return String.format(
            "%s films typically perform best in %s during specific seasonal windows. " +
            "In %s, consider local holidays, weather patterns, and competing releases. " +
            "Summer blockbusters (May-Aug) dominate action and superhero content, while " +
            "dramas thrive in awards season (Oct-Dec). Family films peak during school holidays " +
            "and major cultural celebrations.",
            genre, targetRegion, targetRegion
        );
    }

    /**
     * Get upcoming releases for a region to identify crowded/open windows.
     */
    public Map<String, Object> getRegionCalendar(String region) {
        LocalDate startDate = LocalDate.now();
        LocalDate endDate = startDate.plusMonths(6);

        List<Movie> upcomingReleases = movieRepository.findAll().stream()
            .filter(m -> m.getReleaseDate() != null)
            .filter(m -> !m.getReleaseDate().isBefore(startDate) && !m.getReleaseDate().isAfter(endDate))
            .sorted(Comparator.comparing(Movie::getReleaseDate))
            .collect(Collectors.toList());

        Map<String, Object> result = new HashMap<>();
        result.put("region", region);
        result.put("period", Map.of("start", startDate, "end", endDate));
        result.put("upcomingReleases", upcomingReleases);
        result.put("busyWindows", identifyBusyWindows(upcomingReleases));
        result.put("openWindows", identifyOpenWindows(startDate, endDate, upcomingReleases));

        return result;
    }

    private List<Map<String, Object>> identifyBusyWindows(List<Movie> releases) {
        Map<YearMonth, Long> releasesPerMonth = releases.stream()
            .collect(Collectors.groupingBy(
                m -> YearMonth.from(m.getReleaseDate()),
                Collectors.counting()
            ));

        return releasesPerMonth.entrySet().stream()
            .filter(e -> e.getValue() >= 3)
            .map(e -> {
                Map<String, Object> row = new HashMap<>();
                row.put("month", e.getKey().toString());
                row.put("releaseCount", e.getValue());
                row.put("intensity", "HIGH");
                return row;
            })
            .collect(Collectors.toList());
    }

    private List<Map<String, Object>> identifyOpenWindows(LocalDate start, LocalDate end,
                                                          List<Movie> releases) {
        List<Map<String, Object>> openWindows = new ArrayList<>();

        Map<YearMonth, Long> releasesPerMonth = releases.stream()
            .collect(Collectors.groupingBy(
                m -> YearMonth.from(m.getReleaseDate()),
                Collectors.counting()
            ));

        LocalDate current = start;
        while (current.isBefore(end)) {
            YearMonth ym = YearMonth.from(current);
            long count = releasesPerMonth.getOrDefault(ym, 0L);

            if (count <= 1) {
                openWindows.add(Map.of(
                    "month", ym.toString(),
                    "releaseCount", count,
                    "opportunity", "HIGH"
                ));
            }

            current = current.plusMonths(1);
        }

        return openWindows;
    }

    // ===== Result Types =====

    public static class ReleaseTimingResult {
        private final List<RecommendedDate> recommendedDates;
        private final List<AvoidDate> avoidDates;
        private final List<CompetingRelease> competingReleases;
        private final String seasonalInsight;

        public ReleaseTimingResult(List<RecommendedDate> recommendedDates,
                                  List<AvoidDate> avoidDates,
                                  List<CompetingRelease> competingReleases,
                                  String seasonalInsight) {
            this.recommendedDates = recommendedDates;
            this.avoidDates = avoidDates;
            this.competingReleases = competingReleases;
            this.seasonalInsight = seasonalInsight;
        }

        public List<RecommendedDate> getRecommendedDates() { return recommendedDates; }
        public List<AvoidDate> getAvoidDates() { return avoidDates; }
        public List<CompetingRelease> getCompetingReleases() { return competingReleases; }
        public String getSeasonalInsight() { return seasonalInsight; }
    }

    public static class RecommendedDate {
        private final String date;
        private final double score;
        private final String reasoning;

        public RecommendedDate(String date, double score, String reasoning) {
            this.date = date;
            this.score = score;
            this.reasoning = reasoning;
        }

        public String getDate() { return date; }
        public double getScore() { return score; }
        public String getReasoning() { return reasoning; }
    }

    public static class AvoidDate {
        private final String date;
        private final String reason;

        public AvoidDate(String date, String reason) {
            this.date = date;
            this.reason = reason;
        }

        public String getDate() { return date; }
        public String getReason() { return reason; }
    }

    public static class CompetingRelease {
        private final String title;
        private final String date;
        private final String genre;
        private final String riskLevel;

        public CompetingRelease(String title, String date, String genre, String riskLevel) {
            this.title = title;
            this.date = date;
            this.genre = genre;
            this.riskLevel = riskLevel;
        }

        public String getTitle() { return title; }
        public String getDate() { return date; }
        public String getGenre() { return genre; }
        public String getRiskLevel() { return riskLevel; }
    }
}
