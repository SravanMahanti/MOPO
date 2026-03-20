package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.entity.PiracyShieldReport;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyShieldReportRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;

/**
 * Piracy Shield Service
 *
 * Provides predictive piracy alerting and risk assessment for films,
 * monitoring potential threats BEFORE release.
 */
@Service
public class PiracyShieldService {

    private static final Logger log = LoggerFactory.getLogger(PiracyShieldService.class);

    private final PiracyShieldReportRepository repository;
    private final MovieRepository movieRepository;
    private final AiProviderService aiProviderService;
    private final ObjectMapper objectMapper;

    public PiracyShieldService(PiracyShieldReportRepository repository,
                              MovieRepository movieRepository,
                              AiProviderService aiProviderService,
                              ObjectMapper objectMapper) {
        this.repository = repository;
        this.movieRepository = movieRepository;
        this.aiProviderService = aiProviderService;
        this.objectMapper = objectMapper;
    }

    /**
     * Assess piracy risk for a film
     */
    public PiracyRiskAssessment assessPiracyRisk(Long movieId) {
        log.info("Assessing piracy risk for movie: {}", movieId);

        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not found: " + movieId));

        PiracyRiskAssessment assessment = new PiracyRiskAssessment();
        assessment.movieId = movieId;
        assessment.movieTitle = movie.getTitle();

        // Calculate base risk score (0-100)
        int baseScore = 0;
        assessment.riskFactors = new ArrayList<>();

        // Factor 1: Cast popularity (high-profile cast = higher piracy target)
        int castScore = evaluateCastRisk(movie.getCast());
        baseScore += castScore;
        assessment.riskFactors.add(new RiskFactor(
                "Cast Popularity",
                castScore,
                "High-profile cast attracts piracy attempts",
                "Implement stronger watermarking and screening protocols"
        ));

        // Factor 2: Genre piracy susceptibility
        int genreScore = evaluateGenreRisk(movie.getGenre());
        baseScore += genreScore;
        assessment.riskFactors.add(new RiskFactor(
                "Genre Piracy Factor",
                genreScore,
                "Action/superhero films are most frequently pirated",
                "Accelerate release windows; consider day-and-date platforms"
        ));

        // Factor 3: Days until release
        int daysScore = evaluateDaysToReleaseRisk(movie.getReleaseDate());
        baseScore += daysScore;
        assessment.riskFactors.add(new RiskFactor(
                "Release Proximity",
                daysScore,
                "Risk increases exponentially as release date approaches",
                "Intensify security measures in final 30 days pre-release"
        ));

        // Factor 4: Distribution type (theatrical, limited, streaming)
        int distributionScore = evaluateDistributionRisk(movie);
        baseScore += distributionScore;
        assessment.riskFactors.add(new RiskFactor(
                "Distribution Strategy",
                distributionScore,
                "Limited/staggered releases extend piracy window",
                "Consider simultaneous global release to minimize leak window"
        ));

        // Factor 5: Festival/screening exposure
        int festivalScore = 15; // Assume festival premiere increases risk
        baseScore += festivalScore;
        assessment.riskFactors.add(new RiskFactor(
                "Festival/Screening Exposure",
                festivalScore,
                "Festival screenings before wide release create piracy risk",
                "Limit screening access; use tracked digital security"
        ));

        // Normalize to 0-100
        assessment.riskScore = Math.min(baseScore, 100);
        assessment.riskLevel = determinRiskLevel(assessment.riskScore);

        // Build timeline showing risk windows
        assessment.timeline = buildRiskTimeline(movie, assessment.riskScore);

        // Generate recommended actions
        assessment.recommendedActions = generateRecommendedActions(assessment);

        // Get AI analysis
        String aiAnalysis = getAiRiskAnalysis(movie, assessment);
        assessment.aiAnalysis = aiAnalysis;

        return assessment;
    }

    /**
     * Generate protection plan for film
     */
    public ProtectionPlan generateProtectionPlan(Long movieId) {
        log.info("Generating protection plan for movie: {}", movieId);

        Movie movie = movieRepository.findById(movieId)
                .orElseThrow(() -> new RuntimeException("Movie not found: " + movieId));

        PiracyRiskAssessment risk = assessPiracyRisk(movieId);

        ProtectionPlan plan = new ProtectionPlan();
        plan.movieId = movieId;
        plan.movieTitle = movie.getTitle();
        plan.generatedAt = new Date();

        // Watermarking recommendations
        plan.watermarkingStrategy = new ArrayList<>();
        plan.watermarkingStrategy.add("Frame-accurate forensic watermarking on all digital deliverables");
        plan.watermarkingStrategy.add("Embed unique watermarks for each screening/theatrical print");
        plan.watermarkingStrategy.add("QR-coded metadata in digital files for chain-of-custody tracking");
        if (risk.riskLevel.equals("CRITICAL") || risk.riskLevel.equals("HIGH")) {
            plan.watermarkingStrategy.add("Consider dual-layer watermarking with temporal watermarks");
        }

        // Screening protocols
        plan.screeningProtocols = new ArrayList<>();
        plan.screeningProtocols.add("Mandatory pre-screening security briefing for all attendees");
        plan.screeningProtocols.add("Confiscate recording devices at festival/preview screenings");
        plan.screeningProtocols.add("Limited invite-only screenings with signed NDAs");
        plan.screeningProtocols.add("Install detection systems for unauthorized recording");
        if ("CRITICAL".equals(risk.riskLevel)) {
            plan.screeningProtocols.add("Require biometric access control for VIP screenings");
        }

        // Distribution window optimization
        plan.distributionWindowStrategy = """
                Minimize the gap between festival/limited release and wide distribution.
                Consider simultaneous release across major territories to reduce piracy window.
                For high-risk films, avoid extended festival circuit before commercial release.
                Implement staggered platform releases (theatrical → PVOD → SVOD) within 4-6 weeks max.
                """;

        // Takedown strategy
        plan.takedownStrategy = new ArrayList<>();
        plan.takedownStrategy.add("Pre-prepared DMCA takedown notices for major piracy platforms");
        plan.takedownStrategy.add("Daily monitoring of torrent sites, streaming platforms, and social media");
        plan.takedownStrategy.add("Automated detection of watermarked content across the web");
        plan.takedownStrategy.add("Establish relationships with anti-piracy services (e.g., BayTSP, DtecT)");
        plan.takedownStrategy.add("Legal coordination with international film bodies for global takedowns");

        // Technical measures
        plan.technicalMeasures = new ArrayList<>();
        plan.technicalMeasures.add("DRM protection on all digital releases (FairPlay, PlayReady, Widevine)");
        plan.technicalMeasures.add("Geo-blocking for staggered regional releases");
        plan.technicalMeasures.add("Rate limiting and access control for VOD platforms");
        plan.technicalMeasures.add("Blockchain-based fingerprinting for tracking distribution chain");

        // Communication strategy
        plan.communicationStrategy = """
                Announce strong anti-piracy measures publicly to deter attempts.
                Highlight consequences of piracy (legal action, IP blocking).
                Partner with industry groups (MPA, MPAA) for coordinated messaging.
                Engage fans with affordable streaming alternatives.
                """;

        // Get AI-generated insights
        plan.aiGeneratedStrategy = getAiProtectionStrategy(movie, risk);

        return plan;
    }

    /**
     * Save piracy assessment report
     */
    public PiracyShieldReport saveAssessment(Long movieId, Long userId, PiracyRiskAssessment assessment) {
        try {
            PiracyShieldReport report = new PiracyShieldReport(movieId, userId,
                    assessment.riskScore, assessment.riskLevel);
            report.setReportJson(objectMapper.writeValueAsString(assessment));

            return repository.save(report);
        } catch (Exception e) {
            log.error("Error saving piracy assessment: {}", e.getMessage());
            throw new RuntimeException("Failed to save piracy assessment", e);
        }
    }

    /**
     * Get reports for a movie
     */
    public List<PiracyShieldReport> getReportsByMovie(Long movieId) {
        return repository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    // Private helper methods

    private int evaluateCastRisk(String cast) {
        if (cast == null || cast.isEmpty()) return 5;
        // Simple heuristic: number of cast members as proxy for prominence
        int memberCount = cast.split(",").length;
        return Math.min(memberCount * 3, 25);
    }

    private int evaluateGenreRisk(String genre) {
        if (genre == null) return 10;
        int score = 10;
        if (genre.toLowerCase().contains("action")) score += 15;
        if (genre.toLowerCase().contains("superhero")) score += 20;
        if (genre.toLowerCase().contains("drama")) score += 5;
        if (genre.toLowerCase().contains("documentary")) score -= 5;
        return Math.min(score, 35);
    }

    private int evaluateDaysToReleaseRisk(LocalDate releaseDate) {
        if (releaseDate == null) return 10;
        long daysUntilRelease = ChronoUnit.DAYS.between(LocalDate.now(), releaseDate);

        if (daysUntilRelease < 0) return 0; // Already released
        if (daysUntilRelease < 14) return 30; // Critical window
        if (daysUntilRelease < 30) return 20;
        if (daysUntilRelease < 90) return 10;
        return 5;
    }

    private int evaluateDistributionRisk(Movie movie) {
        // Without distribution metadata, assume theatrical wide release is standard (moderate risk)
        return 15;
    }

    private String determinRiskLevel(int score) {
        if (score >= 80) return "CRITICAL";
        if (score >= 60) return "HIGH";
        if (score >= 40) return "MEDIUM";
        return "LOW";
    }

    private List<RiskTimeline> buildRiskTimeline(Movie movie, int baseScore) {
        List<RiskTimeline> timeline = new ArrayList<>();

        if (movie.getReleaseDate() != null) {
            long daysToRelease = ChronoUnit.DAYS.between(LocalDate.now(), movie.getReleaseDate());

            if (daysToRelease > 90) {
                timeline.add(new RiskTimeline(
                        "90+ Days Pre-Release",
                        "LOW",
                        "Routine security measures, industry monitoring"
                ));
            }
            if (daysToRelease > 30) {
                timeline.add(new RiskTimeline(
                        "30-90 Days Pre-Release",
                        "MEDIUM",
                        "Increase watermarking checks, begin takedown preparation"
                ));
            }
            timeline.add(new RiskTimeline(
                    "14-30 Days Pre-Release",
                    "HIGH",
                    "Intensive monitoring, festival security, advanced detection"
            ));
            timeline.add(new RiskTimeline(
                    "0-14 Days Pre-Release",
                    "CRITICAL",
                    "24/7 monitoring, daily takedowns, coordinate with platforms"
            ));
            timeline.add(new RiskTimeline(
                    "Post-Release (0-30 Days)",
                    "CRITICAL",
                    "Peak risk window: aggressive anti-piracy campaign"
            ));
        }

        return timeline;
    }

    private List<String> generateRecommendedActions(PiracyRiskAssessment assessment) {
        List<String> actions = new ArrayList<>();

        if ("CRITICAL".equals(assessment.riskLevel)) {
            actions.add("Activate 24/7 anti-piracy monitoring team immediately");
            actions.add("Brief security team on festival/screening protocols");
            actions.add("Prepare legal action documents and takedown templates");
            actions.add("Coordinate with major distribution partners on enforcement");
        } else if ("HIGH".equals(assessment.riskLevel)) {
            actions.add("Establish daily piracy monitoring schedule");
            actions.add("Implement enhanced watermarking on all preview materials");
            actions.add("Restrict screening access with signed NDAs");
        }

        actions.add("Audit digital supply chain for security gaps");
        actions.add("Test DRM implementation across target platforms");
        actions.add("Brief marketing team on safe social media practices");

        return actions;
    }

    private String getAiRiskAnalysis(Movie movie, PiracyRiskAssessment assessment) {
        try {
            String systemPrompt = """
                    You are a piracy risk analyst for the film industry.
                    Analyze this film's piracy risk profile and provide strategic recommendations.
                    Consider the film's characteristics, genre, release schedule, and distribution strategy.
                    """;

            String userMessage = String.format("""
                    Film: %s
                    Genre: %s
                    Release Date: %s
                    Risk Score: %d/100
                    Risk Level: %s

                    Primary Risk Factors: %s

                    Provide 2-3 specific recommendations to mitigate piracy risk for this film.
                    """,
                    assessment.movieTitle,
                    movie.getGenre(),
                    movie.getReleaseDate(),
                    assessment.riskScore,
                    assessment.riskLevel,
                    assessment.riskFactors.stream()
                            .limit(3)
                            .map(f -> f.factor)
                            .reduce((a, b) -> a + ", " + b)
                            .orElse("unknown")
            );

            Optional<String> response = aiProviderService.sendMessage(systemPrompt, userMessage);
            return response.orElse("Unable to generate risk analysis at this time.");
        } catch (Exception e) {
            log.error("Error generating AI risk analysis: {}", e.getMessage());
            return "Unable to generate AI analysis due to service error.";
        }
    }

    private String getAiProtectionStrategy(Movie movie, PiracyRiskAssessment risk) {
        try {
            String systemPrompt = """
                    You are a film anti-piracy strategist.
                    Design a comprehensive protection strategy for this film based on its risk profile.
                    Be specific and actionable.
                    """;

            String userMessage = String.format("""
                    Film: %s (%s)
                    Genre: %s
                    Risk Level: %s

                    Design a tailored anti-piracy strategy including: watermarking approach,
                    screening protocols, distribution optimization, and takedown procedures.
                    """,
                    movie.getTitle(),
                    movie.getReleaseDate(),
                    movie.getGenre(),
                    risk.riskLevel
            );

            Optional<String> response = aiProviderService.sendMessage(systemPrompt, userMessage);
            return response.orElse("Unable to generate protection strategy at this time.");
        } catch (Exception e) {
            log.error("Error generating AI protection strategy: {}", e.getMessage());
            return "Unable to generate strategy due to service error.";
        }
    }

    // DTOs
    public static class PiracyRiskAssessment {
        public Long movieId;
        public String movieTitle;
        public int riskScore;
        public String riskLevel;
        public List<RiskFactor> riskFactors;
        public List<RiskTimeline> timeline;
        public List<String> recommendedActions;
        public String aiAnalysis;
    }

    public static class RiskFactor {
        public String factor;
        public int impact;
        public String description;
        public String mitigation;

        public RiskFactor() {
        }

        public RiskFactor(String factor, int impact, String description, String mitigation) {
            this.factor = factor;
            this.impact = impact;
            this.description = description;
            this.mitigation = mitigation;
        }
    }

    public static class RiskTimeline {
        public String period;
        public String riskLevel;
        public String action;

        public RiskTimeline() {
        }

        public RiskTimeline(String period, String riskLevel, String action) {
            this.period = period;
            this.riskLevel = riskLevel;
            this.action = action;
        }
    }

    public static class ProtectionPlan {
        public Long movieId;
        public String movieTitle;
        public Date generatedAt;
        public List<String> watermarkingStrategy;
        public List<String> screeningProtocols;
        public String distributionWindowStrategy;
        public List<String> takedownStrategy;
        public List<String> technicalMeasures;
        public String communicationStrategy;
        public String aiGeneratedStrategy;
    }
}
