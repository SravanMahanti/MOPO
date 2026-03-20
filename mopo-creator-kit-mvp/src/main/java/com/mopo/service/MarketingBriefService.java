package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.MarketingBrief;
import com.mopo.entity.Movie;
import com.mopo.repository.MarketingBriefRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.*;

/**
 * Generates comprehensive AI-powered marketing briefs for films.
 * Analyzes movie metadata, audience data, and budget parameters to create
 * actionable marketing strategies covering audience targeting, messaging,
 * channel strategy, timeline, budget allocation, and KPIs.
 */
@Service
public class MarketingBriefService {

    private static final Logger log = LoggerFactory.getLogger(MarketingBriefService.class);

    private static final String SYSTEM_PROMPT = """
        You are MOPO's AI Marketing Strategist — an expert in film marketing with deep knowledge of:
        - Target audience psychographics and media consumption patterns
        - Digital and traditional marketing channel effectiveness for films
        - Budget allocation strategies for different distribution models
        - Campaign timing and release window optimization
        - Competitive positioning and differentiation
        - KPI frameworks for measuring marketing success

        Your task is to generate a comprehensive marketing brief in JSON format ONLY (no markdown, no commentary).
        The brief should include:
        - Executive summary of the strategy
        - Primary and secondary audience profiles
        - Key messaging (tagline, elevator pitch, press angle, social hook)
        - Channel strategy with budget allocation percentages and tactics
        - Campaign timeline with phases and activities
        - Detailed budget breakdown
        - Competitive positioning insights
        - Measurable KPIs with targets

        Guidelines:
        - Be specific and actionable — producers need concrete tactics, not generic advice
        - Customize recommendations based on genre, budget, and distribution type
        - Include regional considerations for target markets
        - Emphasize unique selling points and emotional hooks
        - Allocate budget realistically: indie films = digital focus, theatrical = broader spend
        - Timeline should be 12+ weeks pre-release minimum
        - Always include social media as primary channel for indie/streaming films
        - Reference industry benchmarks where applicable
        """;

    @Autowired
    private AiProviderService aiProviderService;

    @Autowired
    private AudienceDnaService audienceDnaService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private MarketingBriefRepository briefRepository;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Generate a comprehensive marketing brief for a film
     */
    public MarketingBrief generateMarketingBrief(Long movieId, Long userId, MarketingBriefInput input) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            throw new IllegalArgumentException("Movie not found: " + movieId);
        }

        Movie movie = movieOpt.get();

        // Build the AI prompt with full movie context
        String prompt = buildMarketingPrompt(movie, input);

        // Try to get AI-generated brief, fallback to template-based
        String briefJson = aiProviderService.sendMessage(SYSTEM_PROMPT, prompt)
                .orElseGet(() -> generateTemplateBrief(movie, input));

        // Save the brief
        MarketingBrief brief = new MarketingBrief();
        brief.setMovie(movie);
        brief.setUserId(userId);
        brief.setBudget(input.budget);
        brief.setTargetRegions(String.join(",", input.targetRegions));
        brief.setReleaseDate(input.releaseDate);
        brief.setDistributionType(input.distributionType);
        brief.setBriefJson(briefJson);
        brief.setCreatedAt(LocalDateTime.now());
        brief.setUpdatedAt(LocalDateTime.now());

        MarketingBrief saved = briefRepository.save(brief);
        log.info("Generated marketing brief for movie {} (budget: ${})", movieId, input.budget);
        return saved;
    }

    /**
     * Get all saved briefs for a movie
     */
    public List<MarketingBrief> getBriefsByMovie(Long movieId) {
        return briefRepository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    /**
     * Get a specific brief
     */
    public Optional<MarketingBrief> getBrief(Long briefId) {
        return briefRepository.findById(briefId);
    }

    /**
     * Build the detailed prompt for AI to generate a marketing brief
     */
    private String buildMarketingPrompt(Movie movie, MarketingBriefInput input) {
        StringBuilder prompt = new StringBuilder();

        prompt.append("Generate a marketing brief for the following film:\n\n");
        prompt.append("FILM DETAILS:\n");
        prompt.append("- Title: ").append(movie.getTitle()).append("\n");
        prompt.append("- Genre: ").append(movie.getGenre()).append("\n");
        prompt.append("- Director: ").append(movie.getDirector()).append("\n");
        prompt.append("- Cast: ").append(movie.getCast()).append("\n");
        prompt.append("- Runtime: ").append(movie.getRuntimeMinutes()).append(" minutes\n");
        prompt.append("- Language: ").append(movie.getLanguage()).append("\n");
        prompt.append("- Certification: ").append(movie.getCertification()).append("\n");

        if (movie.getDescription() != null) {
            prompt.append("- Synopsis: ").append(movie.getDescription()).append("\n");
        }
        if (movie.getTagline() != null) {
            prompt.append("- Tagline: ").append(movie.getTagline()).append("\n");
        }

        prompt.append("\nMARKETING PARAMETERS:\n");
        prompt.append("- Marketing Budget: $").append(input.budget).append("\n");
        prompt.append("- Target Regions: ").append(String.join(", ", input.targetRegions)).append("\n");
        prompt.append("- Release Date: ").append(input.releaseDate).append("\n");
        prompt.append("- Distribution Type: ").append(input.distributionType).append("\n");

        // Try to add audience DNA if available
        try {
            var audienceDna = audienceDnaService.generateAudienceProfile(movie.getId());
            if (audienceDna != null) {
                prompt.append("\nAUDIENCE INSIGHTS (from Audience DNA profile):\n");
                var primary = audienceDna.getPrimaryAudience();
                if (primary != null) {
                    prompt.append("- Primary audience age: ").append(primary.getAgeRange()).append("\n");
                    prompt.append("- Primary interests: ").append(primary.getInterests()).append("\n");
                }
            }
        } catch (Exception e) {
            log.debug("Could not load audience DNA for brief generation", e);
        }

        prompt.append("\nGenerate a professional, actionable marketing brief in valid JSON format.");
        prompt.append(" Return ONLY the JSON object with no additional text or markdown formatting.\n");

        return prompt.toString();
    }

    /**
     * Fallback: Generate a template-based brief when AI is unavailable
     * Uses industry best practices and heuristics based on genre and budget
     */
    private String generateTemplateBrief(Movie movie, MarketingBriefInput input) {
        log.warn("Generating fallback marketing brief for movie {} (AI unavailable)", movie.getId());

        Map<String, Object> brief = new LinkedHashMap<>();

        // Executive summary
        brief.put("executiveSummary", generateExecutiveSummary(movie, input));

        // Target audience
        Map<String, Object> targetAudience = new LinkedHashMap<>();
        targetAudience.put("primary", generatePrimaryAudience(movie));
        targetAudience.put("secondary", generateSecondaryAudience(movie));
        brief.put("targetAudience", targetAudience);

        // Key messaging
        Map<String, Object> keyMessaging = new LinkedHashMap<>();
        keyMessaging.put("tagline", generateTagline(movie));
        keyMessaging.put("elevatorPitch", generateElevatorPitch(movie));
        keyMessaging.put("pressAngle", generatePressAngle(movie));
        keyMessaging.put("socialHook", generateSocialHook(movie));
        brief.put("keyMessaging", keyMessaging);

        // Channel strategy
        brief.put("channelStrategy", generateChannelStrategy(input));

        // Timeline
        brief.put("timeline", generateTimeline(input));

        // Budget allocation
        brief.put("budgetAllocation", generateBudgetAllocation(input));

        // Competitive positioning
        brief.put("competitivePositioning", generateCompetitivePositioning(movie));

        // KPIs
        brief.put("kpis", generateKpis(input));

        try {
            return objectMapper.writerWithDefaultPrettyPrinter().writeValueAsString(brief);
        } catch (Exception e) {
            log.error("Error serializing fallback brief", e);
            return "{}";
        }
    }

    private String generateExecutiveSummary(Movie movie, MarketingBriefInput input) {
        String distType = input.distributionType.toLowerCase();
        if (distType.contains("theatrical")) {
            return "Multi-channel marketing strategy focusing on theatrical awareness, critic engagement, and opening weekend momentum. " +
                   "Emphasis on press, influencer partnerships, and traditional media alongside digital campaigns.";
        } else if (distType.contains("streaming")) {
            return "Digital-first marketing strategy optimized for platform discovery and audience acquisition. " +
                   "Focus on social media, content creators, and targeted streaming platform promotion.";
        } else {
            return "Hybrid marketing approach balancing theatrical momentum with streaming audience acquisition. " +
                   "Coordinated campaigns across traditional and digital channels with staggered timing.";
        }
    }

    private Map<String, Object> generatePrimaryAudience(Movie movie) {
        Map<String, Object> primary = new LinkedHashMap<>();
        String genre = movie.getGenre() != null ? movie.getGenre().toLowerCase() : "";

        if (genre.contains("action") || genre.contains("thriller")) {
            primary.put("description", "Action enthusiasts and thriller fans seeking high-energy entertainment");
            primary.put("ageRange", "18-44");
            primary.put("interests", Arrays.asList("action sequences", "suspense", "blockbuster entertainment", "franchise appeal"));
        } else if (genre.contains("romance") || genre.contains("drama")) {
            primary.put("description", "Character-driven narrative enthusiasts and emotional storytelling fans");
            primary.put("ageRange", "25-54");
            primary.put("interests", Arrays.asList("character development", "emotional narratives", "relationship stories", "awards-worthy content"));
        } else if (genre.contains("horror")) {
            primary.put("description", "Horror genre devotees and thrill-seekers");
            primary.put("ageRange", "18-40");
            primary.put("interests", Arrays.asList("horror subgenres", "scares and suspense", "creature features", "cult classics"));
        } else {
            primary.put("description", "Core audience for this genre");
            primary.put("ageRange", "18-45");
            primary.put("interests", Arrays.asList("compelling storytelling", "quality cinema", "cultural relevance"));
        }

        return primary;
    }

    private Map<String, Object> generateSecondaryAudience(Movie movie) {
        Map<String, Object> secondary = new LinkedHashMap<>();
        secondary.put("description", "Broader audience attracted by cast, director reputation, or cultural zeitgeist");
        secondary.put("ageRange", "13-65");
        secondary.put("interests", Arrays.asList("entertainment", "social experience", "award buzz", "word-of-mouth recommendations"));
        return secondary;
    }

    private String generateTagline(Movie movie) {
        String genre = movie.getGenre() != null ? movie.getGenre().toLowerCase() : "";
        if (genre.contains("action")) return "The action you didn't see coming.";
        if (genre.contains("horror")) return "Fear has a new face.";
        if (genre.contains("romance")) return "A love story you'll never forget.";
        if (genre.contains("comedy")) return "Laugh until it hurts.";
        return "The film everyone's talking about.";
    }

    private String generateElevatorPitch(Movie movie) {
        String title = movie.getTitle();
        String genre = movie.getGenre() != null ? movie.getGenre() : "film";
        return "A compelling " + genre + " that explores timeless human themes while delivering " +
               "compelling entertainment. " + title + " is essential viewing.";
    }

    private String generatePressAngle(Movie movie) {
        if (movie.getDirector() != null) {
            return "Focus on director's artistic vision and filmmaking innovation. Position as" +
                   " significant work from " + movie.getDirector() + ".";
        }
        return "Position as innovative entry in genre. Emphasize thematic relevance and cultural resonance.";
    }

    private String generateSocialHook(Movie movie) {
        return "Behind-the-scenes content, fan theories, cast interviews, and user-generated content campaigns. " +
               "Leverage trending audio and visual formats on TikTok/Instagram Reels.";
    }

    private List<Map<String, Object>> generateChannelStrategy(MarketingBriefInput input) {
        List<Map<String, Object>> channels = new ArrayList<>();
        double budget = input.budget.doubleValue();
        String distType = input.distributionType.toLowerCase();

        if (distType.contains("theatrical")) {
            channels.add(createChannelEntry("Traditional Media", 30,
                Arrays.asList("TV spots", "Radio ads", "Print partnerships", "Billboard campaigns"),
                "12 weeks pre-release through opening"));
            channels.add(createChannelEntry("Digital & Social Media", 35,
                Arrays.asList("TikTok/Reels campaigns", "YouTube pre-rolls", "Instagram awareness", "Twitter/X engagement"),
                "8 weeks pre-release through opening"));
            channels.add(createChannelEntry("PR & Press", 20,
                Arrays.asList("Press screenings", "Critics previews", "Interview tour", "Film festival submissions"),
                "16 weeks pre-release through opening"));
            channels.add(createChannelEntry("Influencer & Creator", 10,
                Arrays.asList("Creator collaborations", "Influencer premieres", "Behind-the-scenes access"),
                "6 weeks pre-release"));
            channels.add(createChannelEntry("Partnerships", 5,
                Arrays.asList("Brand integrations", "Cross-promotions", "Theater partnerships"),
                "4 weeks pre-release"));
        } else if (distType.contains("streaming")) {
            channels.add(createChannelEntry("Social Media", 40,
                Arrays.asList("TikTok campaigns", "Instagram Reels", "YouTube Shorts", "Trending audio content"),
                "4 weeks pre-release through 2 weeks post"));
            channels.add(createChannelEntry("Platform Marketing", 25,
                Arrays.asList("Platform homepage placement", "Email marketing", "Algorithm optimization"),
                "2 weeks pre-release through 4 weeks post"));
            channels.add(createChannelEntry("Influencer & Creator", 20,
                Arrays.asList("Creator early access", "Review partnerships", "Content seeding"),
                "3 weeks pre-release through opening"));
            channels.add(createChannelEntry("Paid Digital Ads", 10,
                Arrays.asList("YouTube ads", "Social media ads", "Search advertising"),
                "2 weeks pre-release"));
            channels.add(createChannelEntry("PR & Press", 5,
                Arrays.asList("Media coverage", "Podcast interviews", "Digital publications"),
                "3 weeks pre-release"));
        } else {
            // Hybrid
            channels.add(createChannelEntry("Social Media", 30,
                Arrays.asList("Multi-platform campaigns", "Influencer partnerships", "User-generated content"),
                "8 weeks pre-release"));
            channels.add(createChannelEntry("Digital Ads", 25,
                Arrays.asList("YouTube", "Social platforms", "Programmatic display"),
                "6 weeks pre-release"));
            channels.add(createChannelEntry("Theatrical Campaign", 20,
                Arrays.asList("TV/radio spots", "Print ads", "Outdoor advertising"),
                "8 weeks pre-release"));
            channels.add(createChannelEntry("Influencer & Content", 15,
                Arrays.asList("Creator partnerships", "Behind-the-scenes content", "Exclusive previews"),
                "6 weeks pre-release"));
            channels.add(createChannelEntry("PR & Press", 10,
                Arrays.asList("Media coverage", "Critic screenings", "Interview campaigns"),
                "10 weeks pre-release"));
        }

        return channels;
    }

    private Map<String, Object> createChannelEntry(String channel, int budgetPct, List<String> tactics, String timing) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("channel", channel);
        entry.put("budget_pct", budgetPct);
        entry.put("tactics", tactics);
        entry.put("timing", timing);
        return entry;
    }

    private List<Map<String, Object>> generateTimeline(MarketingBriefInput input) {
        List<Map<String, Object>> timeline = new ArrayList<>();

        timeline.add(createTimelinePhase("Awareness", "-12 to -8",
            Arrays.asList("Announce production/acquisition", "Release official poster and trailer",
                         "Launch social media accounts", "Seed industry awareness", "Begin influencer outreach")));
        timeline.add(createTimelinePhase("Anticipation", "-8 to -4",
            Arrays.asList("Major marketing campaign launch", "Media interviews and press junkets",
                         "Influencer content seeding", "Platform optimization", "Community building")));
        timeline.add(createTimelinePhase("Launch", "-4 to 0",
            Arrays.asList("Campaign intensification", "Press screenings and critic reviews",
                         "Opening weekend push", "Live events and premieres", "Final push campaigns")));
        timeline.add(createTimelinePhase("Sustain", "0 to +4",
            Arrays.asList("Maintain momentum with user-generated content", "Leverage positive reviews",
                         "Second-week strategies", "International rollout", "Awards consideration campaigns")));

        return timeline;
    }

    private Map<String, Object> createTimelinePhase(String phase, String weeks, List<String> activities) {
        Map<String, Object> entry = new LinkedHashMap<>();
        entry.put("phase", phase);
        entry.put("weeks", weeks);
        entry.put("activities", activities);
        return entry;
    }

    private Map<String, Object> generateBudgetAllocation(MarketingBriefInput input) {
        Map<String, Object> budgetData = new LinkedHashMap<>();
        double total = input.budget.doubleValue();
        String distType = input.distributionType.toLowerCase();

        budgetData.put("total", total);

        List<Map<String, Object>> breakdown = new ArrayList<>();

        if (distType.contains("theatrical")) {
            breakdown.add(createBudgetItem("Paid Digital Advertising", 0.25 * total));
            breakdown.add(createBudgetItem("Traditional Media (TV/Radio/Print)", 0.25 * total));
            breakdown.add(createBudgetItem("Influencer & Creator Partnerships", 0.15 * total));
            breakdown.add(createBudgetItem("PR & Press Outreach", 0.15 * total));
            breakdown.add(createBudgetItem("Events & Premieres", 0.10 * total));
            breakdown.add(createBudgetItem("Content Production", 0.07 * total));
            breakdown.add(createBudgetItem("Monitoring & Analytics", 0.03 * total));
        } else if (distType.contains("streaming")) {
            breakdown.add(createBudgetItem("Paid Social Media Ads", 0.30 * total));
            breakdown.add(createBudgetItem("Influencer & Creator Partnerships", 0.25 * total));
            breakdown.add(createBudgetItem("Content Production", 0.20 * total));
            breakdown.add(createBudgetItem("Platform Partnerships", 0.12 * total));
            breakdown.add(createBudgetItem("PR & Media Coverage", 0.08 * total));
            breakdown.add(createBudgetItem("Analytics & Tools", 0.05 * total));
        } else {
            breakdown.add(createBudgetItem("Paid Digital Advertising", 0.20 * total));
            breakdown.add(createBudgetItem("Traditional Media", 0.20 * total));
            breakdown.add(createBudgetItem("Influencer Partnerships", 0.18 * total));
            breakdown.add(createBudgetItem("PR & Press", 0.15 * total));
            breakdown.add(createBudgetItem("Content Production", 0.15 * total));
            breakdown.add(createBudgetItem("Events & Activations", 0.07 * total));
            breakdown.add(createBudgetItem("Analytics & Monitoring", 0.05 * total));
        }

        budgetData.put("breakdown", breakdown);
        return budgetData;
    }

    private Map<String, Object> createBudgetItem(String category, double amount) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("category", category);
        item.put("amount", Math.round(amount * 100.0) / 100.0);
        return item;
    }

    private String generateCompetitivePositioning(Movie movie) {
        String genre = movie.getGenre() != null ? movie.getGenre() : "its category";
        return "Differentiate by emphasizing unique narrative elements, cast appeal, and thematic relevance. " +
               "Position as a fresh take on " + genre + " that stands out through authentic storytelling " +
               "and compelling character development. Highlight what makes this film different from " +
               "competing releases in the same window.";
    }

    private List<Map<String, Object>> generateKpis(MarketingBriefInput input) {
        List<Map<String, Object>> kpis = new ArrayList<>();

        kpis.add(createKpiEntry("Social Media Impressions", "10M+", "Platform native analytics"));
        kpis.add(createKpiEntry("Trailer Views", "5M+", "YouTube Analytics"));
        kpis.add(createKpiEntry("Engagement Rate", "3-5%", "Social media analytics"));
        kpis.add(createKpiEntry("Influencer Campaign Reach", "50M+", "Creator platform analytics"));
        kpis.add(createKpiEntry("Email Open Rate", "25%+", "Email platform reporting"));
        kpis.add(createKpiEntry("Website Traffic", "50% increase pre-release", "Google Analytics"));
        kpis.add(createKpiEntry("Media Mentions", "100+ articles", "Press monitoring tools"));
        kpis.add(createKpiEntry("Opening Weekend Attendance", "Competitive for budget", "Box office tracking"));

        return kpis;
    }

    private Map<String, Object> createKpiEntry(String metric, String target, String measurement) {
        Map<String, Object> kpi = new LinkedHashMap<>();
        kpi.put("metric", metric);
        kpi.put("target", target);
        kpi.put("measurement", measurement);
        return kpi;
    }

    // DTO Classes
    public static class MarketingBriefInput {
        public BigDecimal budget;
        public List<String> targetRegions;
        public String releaseDate;
        public String distributionType; // THEATRICAL, STREAMING, HYBRID

        public MarketingBriefInput() {
        }

        public MarketingBriefInput(BigDecimal budget, List<String> targetRegions,
                                  String releaseDate, String distributionType) {
            this.budget = budget;
            this.targetRegions = targetRegions;
            this.releaseDate = releaseDate;
            this.distributionType = distributionType;
        }
    }
}
