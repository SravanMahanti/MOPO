package com.mopo.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.*;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.TheatreRepository;
import com.mopo.repository.UserRepository;
import com.mopo.service.BoxOfficeService;
import com.mopo.service.MovieTalkService;
import com.mopo.service.PiracyDetectionService;
import com.mopo.service.TmdbService;
import org.springframework.data.domain.Page;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.IOException;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Controller
@RequestMapping("/b2b/analytics")
public class AnalyticsController {

    /** Max rows rendered on piracy detail (export still includes all). */
    private static final int PIRACY_DETAIL_PAGE_SIZE = 250;

    private final BoxOfficeService boxOfficeService;
    private final PiracyDetectionService piracyDetectionService;
    private final MovieTalkService movieTalkService;
    private final TmdbService tmdbService;
    private final MovieRepository movieRepository;
    private final TheatreRepository theatreRepository;
    private final UserRepository userRepository;
    private final ObjectMapper objectMapper;

    public AnalyticsController(BoxOfficeService boxOfficeService, 
                               PiracyDetectionService piracyDetectionService,
                               MovieTalkService movieTalkService,
                               TmdbService tmdbService,
                               MovieRepository movieRepository,
                               TheatreRepository theatreRepository,
                               UserRepository userRepository,
                               ObjectMapper objectMapper) {
        this.boxOfficeService = boxOfficeService;
        this.piracyDetectionService = piracyDetectionService;
        this.movieTalkService = movieTalkService;
        this.tmdbService = tmdbService;
        this.movieRepository = movieRepository;
        this.theatreRepository = theatreRepository;
        this.userRepository = userRepository;
        this.objectMapper = objectMapper;
    }

    // ============ Box Office Analytics ============

    @GetMapping("/box-office")
    public String boxOfficeDashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("movies", boxOfficeService.getAllMovies());
        return "b2b/analytics/box-office";
    }

    @GetMapping("/box-office/{movieId}")
    public String movieBoxOffice(@PathVariable Long movieId, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        
        Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
        if (movieOpt.isEmpty()) {
            return "redirect:/b2b/analytics/box-office";
        }
        
        model.addAttribute("movie", movieOpt.get());
        Map<String, Object> analytics = boxOfficeService.getBoxOfficeAnalytics(movieId);
        model.addAttribute("analytics", analytics);
        model.addAttribute("salesHistory", boxOfficeService.getSalesHistory(movieId));
        model.addAttribute("movies", boxOfficeService.getAllMovies());

        // Chart data as JSON — avoids th:inline JavaScript breaking on BigDecimal / complex types
        try {
            Map<String, Object> charts = new LinkedHashMap<>();
            charts.put("chartDates", analytics.getOrDefault("chartDates", Collections.emptyList()));
            charts.put("chartRevenue", analytics.getOrDefault("chartRevenue", Collections.emptyList()));
            charts.put("chartTickets", analytics.getOrDefault("chartTickets", Collections.emptyList()));
            charts.put("cityBreakdown", analytics.getOrDefault("cityBreakdown", Collections.emptyList()));
            model.addAttribute("boxOfficeChartsJson", objectMapper.writeValueAsString(charts));
        } catch (JsonProcessingException e) {
            model.addAttribute("boxOfficeChartsJson",
                    "{\"chartDates\":[],\"chartRevenue\":[],\"chartTickets\":[],\"cityBreakdown\":[]}");
        }

        return "b2b/analytics/box-office-detail";
    }

    // ============ Piracy Detection ============

    @GetMapping("/piracy")
    public String piracyDashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("movies", boxOfficeService.getAllMovies());
        return "b2b/analytics/piracy";
    }

    @GetMapping("/piracy/{movieId}")
    public String moviePiracy(@PathVariable Long movieId, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        
        Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
        if (movieOpt.isEmpty()) {
            return "redirect:/b2b/analytics/piracy";
        }
        
        model.addAttribute("movie", movieOpt.get());

        Page<PiracyReport> reportPage = piracyDetectionService.getReportsPageForMovie(movieId, 0, PIRACY_DETAIL_PAGE_SIZE);
        model.addAttribute("reports", reportPage.getContent());
        model.addAttribute("reportsTotalCount", reportPage.getTotalElements());
        model.addAttribute("reportsTruncated", reportPage.getTotalElements() > reportPage.getNumberOfElements());

        Map<String, Object> statistics = piracyDetectionService.getPiracyStatistics(movieId);
        model.addAttribute("statistics", statistics);

        try {
            Object ct = statistics.get("byContentType");
            Object rl = statistics.get("byRiskLevel");
            model.addAttribute("byContentTypeChartJson",
                    objectMapper.writeValueAsString(ct != null ? ct : Collections.emptyMap()));
            model.addAttribute("byRiskLevelChartJson",
                    objectMapper.writeValueAsString(rl != null ? rl : Collections.emptyMap()));
        } catch (JsonProcessingException e) {
            model.addAttribute("byContentTypeChartJson", "{}");
            model.addAttribute("byRiskLevelChartJson", "{}");
        }

        return "b2b/analytics/piracy-detail";
    }

    @PostMapping("/piracy/{movieId}/scan")
    public String scanForPiracy(@PathVariable Long movieId, 
                                @RequestParam(required = false) String additionalQuery,
                                RedirectAttributes redirectAttributes) {
        try {
            List<PiracyReport> reports = piracyDetectionService.scanForPiracy(movieId, additionalQuery);
            redirectAttributes.addFlashAttribute("success", 
                "Piracy scan completed! Found " + reports.size() + " new potential piracy sources.");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Scan failed: " + e.getMessage());
        }
        return "redirect:/b2b/analytics/piracy/" + movieId;
    }

    @GetMapping("/piracy/{movieId}/export")
    public ResponseEntity<byte[]> exportPiracyReport(@PathVariable Long movieId) {
        try {
            byte[] excelData = piracyDetectionService.generateExcelReport(movieId);
            
            Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
            String filename = "piracy-report-" + 
                (movieOpt.map(m -> m.getTitle().replace(" ", "-")).orElse("unknown")) + 
                "-" + LocalDate.now() + ".xlsx";
            
            return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(MediaType.parseMediaType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .body(excelData);
        } catch (IOException e) {
            return ResponseEntity.internalServerError().build();
        }
    }

    // ============ Movie Talk / Ratings ============

    @GetMapping("/movie-talk")
    public String movieTalkDashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("movies", boxOfficeService.getAllMovies());
        return "b2b/analytics/movie-talk";
    }

    @GetMapping("/movie-talk/{movieId}")
    public String movieTalkDetail(@PathVariable Long movieId, Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        
        Optional<Movie> movieOpt = boxOfficeService.getMovieById(movieId);
        if (movieOpt.isEmpty()) {
            return "redirect:/b2b/analytics/movie-talk";
        }
        
        Movie movie = movieOpt.get();
        List<MovieRating> ratings = movieTalkService.getRatingsForMovie(movieId);
        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(movieId);

        model.addAttribute("movie", movie);
        model.addAttribute("ratings", ratings);
        model.addAttribute("summary", summary);
        try {
            model.addAttribute("movieTalkChartsJson", buildMovieTalkChartsJson(ratings, summary));
        } catch (JsonProcessingException e) {
            model.addAttribute("movieTalkChartsJson", "{\"ratings\":[],\"twitter\":{}}");
        }
        model.addAttribute("movies", boxOfficeService.getAllMovies());

        return "b2b/analytics/movie-talk-detail";
    }

    /**
     * Chart-only JSON for the movie-talk detail page. Avoids th:inline serialization of JPA entities
     * (nested Movie, LocalDateTime) which can break rendering or produce invalid JavaScript.
     */
    private String buildMovieTalkChartsJson(List<MovieRating> ratings, Map<String, Object> summary)
            throws JsonProcessingException {
        List<Map<String, Object>> chartRatings = new ArrayList<>();
        for (MovieRating r : ratings) {
            if (r.getRating() != null && r.getSource() != null && !r.getSource().isBlank()) {
                Map<String, Object> row = new LinkedHashMap<>();
                row.put("source", r.getSource());
                row.put("rating", r.getRating());
                chartRatings.add(row);
            }
        }
        Map<String, Object> root = new LinkedHashMap<>();
        root.put("ratings", chartRatings);
        Map<String, Object> twitter = new LinkedHashMap<>();
        twitter.put("positivePct", summary.get("twitterPositivePct"));
        twitter.put("neutralPct", summary.get("twitterNeutralPct"));
        twitter.put("negativePct", summary.get("twitterNegativePct"));
        root.put("twitter", twitter);
        return objectMapper.writeValueAsString(root);
    }

    @PostMapping("/movie-talk/{movieId}/refresh")
    public String refreshRatings(@PathVariable Long movieId, RedirectAttributes redirectAttributes) {
        try {
            movieTalkService.refreshRatings(movieId);
            redirectAttributes.addFlashAttribute("success", "Ratings refreshed successfully!");
        } catch (Exception e) {
            redirectAttributes.addFlashAttribute("error", "Failed to refresh ratings: " + e.getMessage());
        }
        return "redirect:/b2b/analytics/movie-talk/" + movieId;
    }

    // ============ Unified Analytics Dashboard ============

    @GetMapping
    public String unifiedDashboard(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        
        List<Movie> movies = boxOfficeService.getAllMovies();
        model.addAttribute("movies", movies);
        
        // Get quick stats for first movie if available
        if (!movies.isEmpty()) {
            Movie firstMovie = movies.get(0);
            model.addAttribute("selectedMovie", firstMovie);
            model.addAttribute("boxOfficeAnalytics", boxOfficeService.getBoxOfficeAnalytics(firstMovie.getId()));
            model.addAttribute("piracyStats", piracyDetectionService.getPiracyStatistics(firstMovie.getId()));
            model.addAttribute("movieTalkSummary", movieTalkService.getMovieTalkSummary(firstMovie.getId()));
        }
        
        return "b2b/analytics/dashboard";
    }

    // ============ API endpoints for AJAX ============

    @GetMapping("/api/box-office/{movieId}")
    @ResponseBody
    public Map<String, Object> getBoxOfficeData(@PathVariable Long movieId) {
        return boxOfficeService.getBoxOfficeAnalytics(movieId);
    }

    @GetMapping("/api/piracy/{movieId}")
    @ResponseBody
    public Map<String, Object> getPiracyData(@PathVariable Long movieId) {
        return piracyDetectionService.getPiracyStatistics(movieId);
    }

    @GetMapping("/api/movie-talk/{movieId}")
    @ResponseBody
    public Map<String, Object> getMovieTalkData(@PathVariable Long movieId) {
        return movieTalkService.getMovieTalkSummary(movieId);
    }

    // ============ TMDB Movie Search & Import ============

    @GetMapping("/movies/search")
    public String movieSearchPage(Authentication authentication, Model model) {
        User user = userRepository.findByEmail(authentication.getName()).orElse(null);
        model.addAttribute("user", user);
        model.addAttribute("tmdbConfigured", tmdbService.isConfigured());
        model.addAttribute("movies", boxOfficeService.getAllMovies());
        return "b2b/analytics/movie-search";
    }

    @GetMapping("/api/movies/search")
    @ResponseBody
    public List<TmdbService.TmdbSearchResult> searchTmdbMovies(@RequestParam String query) {
        return tmdbService.searchMovies(query);
    }

    @PostMapping("/movies/import")
    public String importMovieFromTmdb(@RequestParam Integer tmdbId,
                                      RedirectAttributes redirectAttributes) {
        Optional<Movie> imported = tmdbService.importMovie(tmdbId);
        if (imported.isPresent()) {
            Movie movie = imported.get();
            redirectAttributes.addFlashAttribute("success",
                    "Successfully imported \"" + movie.getTitle() + "\" from TMDB with full metadata, cast, and crew.");
            return "redirect:/b2b/analytics/movie-talk/" + movie.getId();
        } else {
            redirectAttributes.addFlashAttribute("error",
                    "Failed to import movie from TMDB. Check API key configuration.");
            return "redirect:/b2b/analytics/movies/search";
        }
    }

    @PostMapping("/movies/{movieId}/refresh-tmdb")
    public String refreshMovieFromTmdb(@PathVariable Long movieId,
                                       RedirectAttributes redirectAttributes) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            redirectAttributes.addFlashAttribute("error", "Movie not found.");
            return "redirect:/b2b/analytics/box-office";
        }

        Movie movie = movieOpt.get();
        if (movie.getTmdbId() == null) {
            redirectAttributes.addFlashAttribute("error",
                    "This movie has no TMDB ID. Import it from TMDB first.");
            return "redirect:/b2b/analytics/box-office/" + movieId;
        }

        Optional<Movie> refreshed = tmdbService.refreshMovieFromTmdb(movie);
        if (refreshed.isPresent()) {
            redirectAttributes.addFlashAttribute("success",
                    "Movie metadata refreshed from TMDB.");
        } else {
            redirectAttributes.addFlashAttribute("error",
                    "Failed to refresh from TMDB.");
        }
        return "redirect:/b2b/analytics/box-office/" + movieId;
    }
}
