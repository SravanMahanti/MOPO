package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Generates psychographic audience profiles for films using AI.
 * Instead of generic demographics, creates detailed profiles of who will watch and why.
 */
@Service
public class AudienceDnaService {

    private static final Logger log = LoggerFactory.getLogger(AudienceDnaService.class);

    private static final String SYSTEM_PROMPT = """
        You are an expert audience psychographic profiler and film analyst. You excel at understanding
        who watches movies and why, beyond simple demographics. You identify psychographic segments,
        viewing behaviors, emotional drivers, and optimal marketing channels.

        Respond ONLY with a JSON object (no markdown fences, no commentary) with these fields:
        {
          "primaryAudience": {
            "ageRange": "XX-XX",
            "interests": ["interest1", "interest2"],
            "platforms": ["platform1", "platform2"],
            "viewingHabits": "description",
            "psychographicProfile": "paragraph describing their values and motivations"
          },
          "secondaryAudience": {
            "ageRange": "XX-XX",
            "interests": ["interest1", "interest2"],
            "platforms": ["platform1", "platform2"],
            "viewingHabits": "description",
            "psychographicProfile": "paragraph"
          },
          "psychographicTags": ["tag1", "tag2", "tag3"],
          "comparableFilmAudiences": [
            {
              "filmTitle": "title",
              "overlap": 0.0-1.0,
              "reason": "brief explanation"
            }
          ],
          "marketingChannels": [
            {
              "channel": "channel name",
              "effectiveness": 0.0-1.0,
              "reasoning": "brief explanation"
            }
          ],
          "estimatedReach": {
            "domestic": "estimated number or description",
            "international": "estimated number or description"
          }
        }

        Guidelines:
        - Psychographic tags: action-junkie, nostalgia-seeker, art-house-enthusiast, parent, teen, trophy-collector
        - Consider narrative themes, visual style, pacing, emotional impact
        - Identify both mainstream and niche appeal
        - Consider social media behavior and word-of-mouth drivers
        """;

    private final AiProviderService aiProviderService;
    private final MovieRepository movieRepository;
    private final ObjectMapper objectMapper;

    public AudienceDnaService(AiProviderService aiProviderService,
                              MovieRepository movieRepository,
                              ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.movieRepository = movieRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Generate an audience profile for a movie.
     *
     * @param movieId the movie ID
     * @return audience DNA profile
     */
    public AudienceDnaResult generateAudienceProfile(Long movieId) {
        Optional<Movie> movie = movieRepository.findById(movieId);
        if (movie.isEmpty()) {
            return null;
        }

        AudienceDnaResult aiResult = tryAiGeneration(movie.get());
        if (aiResult != null) {
            return aiResult;
        }

        return heuristicProfile(movie.get());
    }

    /**
     * Try AI-powered profile generation first.
     */
    private AudienceDnaResult tryAiGeneration(Movie movie) {
        try {
            String userMessage = buildUserMessage(movie);
            Optional<String> response = aiProviderService.sendMessage(SYSTEM_PROMPT, userMessage);

            if (response.isEmpty()) {
                return null;
            }

            return parseAiResponse(response.get());
        } catch (Exception e) {
            log.warn("AI profile generation failed for movie {}: {}", movie.getId(), e.getMessage());
            return null;
        }
    }

    private String buildUserMessage(Movie movie) {
        List<Movie> comparable = findComparableMovies(movie);

        StringBuilder sb = new StringBuilder();
        sb.append("Generate a detailed psychographic audience profile for this film:\n\n");
        sb.append("Title: ").append(movie.getTitle()).append("\n");
        sb.append("Genre: ").append(movie.getGenre()).append("\n");
        sb.append("Director: ").append(movie.getDirector()).append("\n");
        sb.append("Cast: ").append(movie.getCast()).append("\n");
        sb.append("Language: ").append(movie.getLanguage()).append("\n\n");

        if (movie.getDescription() != null) {
            sb.append("Synopsis: ").append(movie.getDescription()).append("\n\n");
        }

        if (!comparable.isEmpty()) {
            sb.append("Comparable films with similar audiences:\n");
            comparable.forEach(m ->
                sb.append("- ").append(m.getTitle()).append(" (").append(m.getGenre()).append(")\n")
            );
            sb.append("\n");
        }

        sb.append("Identify primary and secondary audiences, psychographic characteristics,\n");
        sb.append("optimal marketing channels, and estimated domestic/international reach.\n");

        return sb.toString();
    }

    private List<Movie> findComparableMovies(Movie movie) {
        List<Movie> allMovies = movieRepository.findAll();
        String genre = movie.getGenre() != null ? movie.getGenre().toLowerCase() : "";

        return allMovies.stream()
            .filter(m -> !m.getId().equals(movie.getId()))
            .filter(m -> m.getGenre() != null && m.getGenre().toLowerCase().contains(genre))
            .limit(5)
            .collect(Collectors.toList());
    }

    private AudienceDnaResult parseAiResponse(String raw) {
        try {
            String cleaned = raw.strip();
            if (cleaned.startsWith("```")) {
                cleaned = cleaned.replaceAll("^```[a-z]*\\s*", "").replaceAll("```\\s*$", "").strip();
            }

            JsonNode node = objectMapper.readTree(cleaned);

            Audience primaryAudience = parseAudience(node.path("primaryAudience"));
            Audience secondaryAudience = parseAudience(node.path("secondaryAudience"));

            List<String> psychographicTags = new ArrayList<>();
            node.path("psychographicTags").forEach(tag ->
                psychographicTags.add(tag.asText())
            );

            List<ComparableFilm> comparableFilms = new ArrayList<>();
            node.path("comparableFilmAudiences").forEach(item ->
                comparableFilms.add(new ComparableFilm(
                    item.path("filmTitle").asText(),
                    item.path("overlap").asDouble(0.5),
                    item.path("reason").asText("")
                ))
            );

            List<MarketingChannel> channels = new ArrayList<>();
            node.path("marketingChannels").forEach(item ->
                channels.add(new MarketingChannel(
                    item.path("channel").asText(),
                    item.path("effectiveness").asDouble(0.5),
                    item.path("reasoning").asText("")
                ))
            );

            EstimatedReach reach = new EstimatedReach(
                node.path("estimatedReach").path("domestic").asText(""),
                node.path("estimatedReach").path("international").asText("")
            );

            return new AudienceDnaResult(primaryAudience, secondaryAudience, psychographicTags,
                                        comparableFilms, channels, reach);
        } catch (Exception e) {
            log.warn("Failed to parse AI audience DNA response: {}", e.getMessage());
            return null;
        }
    }

    private Audience parseAudience(JsonNode node) {
        List<String> interests = new ArrayList<>();
        node.path("interests").forEach(i -> interests.add(i.asText()));

        List<String> platforms = new ArrayList<>();
        node.path("platforms").forEach(p -> platforms.add(p.asText()));

        return new Audience(
            node.path("ageRange").asText("18-65"),
            interests,
            platforms,
            node.path("viewingHabits").asText(""),
            node.path("psychographicProfile").asText("")
        );
    }

    /**
     * Fallback heuristic profile generation when AI is unavailable.
     */
    private AudienceDnaResult heuristicProfile(Movie movie) {
        String genre = movie.getGenre() != null ? movie.getGenre().toLowerCase() : "general";

        Audience primary;
        Audience secondary;
        List<String> psychoTags;
        List<MarketingChannel> channels;

        // Genre-based heuristic profiles
        switch (genre) {
            case "action":
            case "superhero":
                primary = new Audience(
                    "18-45",
                    List.of("adventure", "special effects", "comic books"),
                    List.of("YouTube", "TikTok", "Reddit"),
                    "High engagement with trailers, behind-the-scenes content",
                    "Action-driven, thrill-seeking individuals who value spectacle and visual innovation"
                );
                secondary = new Audience(
                    "45-65",
                    List.of("blockbusters", "franchise films"),
                    List.of("Facebook", "Traditional Media"),
                    "Weekend family viewing",
                    "Classic action fans, nostalgic for franchise legacy"
                );
                psychoTags = List.of("action-junkie", "spectacle-seeker", "franchise-loyalist", "visual-thrill");
                channels = List.of(
                    new MarketingChannel("YouTube", 0.95, "Trailer reach and clips"),
                    new MarketingChannel("TikTok", 0.88, "Meme culture and trending content"),
                    new MarketingChannel("Instagram", 0.82, "Behind-the-scenes content"),
                    new MarketingChannel("IMAX/Premium Formats", 0.90, "Visual spectacle emphasis")
                );
                break;

            case "drama":
                primary = new Audience(
                    "35-60",
                    List.of("character development", "awards season", "literary adaptations"),
                    List.of("Netflix", "Prestige Streaming", "Film Festivals"),
                    "Deliberate, thoughtful viewing",
                    "Intellectually engaged, value depth of narrative and nuanced performances"
                );
                secondary = new Audience(
                    "18-34",
                    List.of("indie cinema", "social commentary"),
                    List.of("Letterboxd", "Criterion Channel", "Instagram"),
                    "Social media discussion and critical engagement",
                    "Cinephiles and culture commentators"
                );
                psychoTags = List.of("cinephile", "award-watcher", "literary-enthusiast", "social-commentator");
                channels = List.of(
                    new MarketingChannel("Film Festivals", 0.92, "Awards season visibility"),
                    new MarketingChannel("Letterboxd", 0.88, "Film enthusiast community"),
                    new MarketingChannel("Podcasts", 0.85, "Deep-dive discussions"),
                    new MarketingChannel("Press Coverage", 0.87, "Critical acclaim messaging")
                );
                break;

            case "comedy":
                primary = new Audience(
                    "18-40",
                    List.of("humor", "relatability", "social gatherings"),
                    List.of("TikTok", "Instagram", "Twitter"),
                    "Social viewing, shares clips, word-of-mouth driven",
                    "Socially connected, meme-literate individuals who bond over humor"
                );
                secondary = new Audience(
                    "40-65",
                    List.of("family entertainment", "feel-good stories"),
                    List.of("Facebook", "Broadcast TV"),
                    "Family outings and casual viewing",
                    "Traditional family audiences seeking light entertainment"
                );
                psychoTags = List.of("humor-driven", "meme-culture", "social-sharer", "feel-good-seeker");
                channels = List.of(
                    new MarketingChannel("TikTok/Reels", 0.92, "Clip virality"),
                    new MarketingChannel("Stand-up/Comedy Podcasts", 0.87, "Cross-promotion"),
                    new MarketingChannel("Influencer Partnerships", 0.89, "Relatable humor partnerships"),
                    new MarketingChannel("Social Media", 0.90, "Organic sharing")
                );
                break;

            case "horror":
                primary = new Audience(
                    "16-35",
                    List.of("suspense", "psychological thrills", "horror subculture"),
                    List.of("TikTok", "YouTube", "Discord"),
                    "High engagement with trailers, reviews, spoiler discussions",
                    "Thrill-seeking, community-oriented horror enthusiasts"
                );
                secondary = new Audience(
                    "35-55",
                    List.of("psychological elements", "thriller aspects"),
                    List.of("Netflix", "AMC+", "Traditional Media"),
                    "Select viewing of prestige horror",
                    "Discerning viewers interested in elevated horror"
                );
                psychoTags = List.of("thrill-seeker", "horror-fan", "community-engaged", "discussion-driver");
                channels = List.of(
                    new MarketingChannel("YouTube Horror Channels", 0.90, "Genre community"),
                    new MarketingChannel("Horror Podcasts", 0.88, "Community discussions"),
                    new MarketingChannel("Reddit/Discord", 0.85, "Fan theories and reactions"),
                    new MarketingChannel("Horror Festivals", 0.87, "Niche community")
                );
                break;

            default:
                primary = new Audience(
                    "18-50",
                    List.of("storytelling", "cinema", "entertainment"),
                    List.of("Netflix", "YouTube", "Social Media"),
                    "Diverse viewing patterns",
                    "General film enthusiasts across age and interest spectrum"
                );
                secondary = new Audience(
                    "50-70",
                    List.of("classic cinema", "streaming convenience"),
                    List.of("Cable TV", "Netflix", "Prime Video"),
                    "Convenient home viewing",
                    "Established viewers seeking quality content"
                );
                psychoTags = List.of("film-enthusiast", "streaming-native", "casual-viewer");
                channels = List.of(
                    new MarketingChannel("Streaming Platforms", 0.85, "Primary distribution"),
                    new MarketingChannel("Social Media", 0.80, "Organic reach"),
                    new MarketingChannel("Traditional Media", 0.75, "Broad awareness")
                );
        }

        List<ComparableFilm> comparable = findComparableMovies(movie).stream()
            .limit(3)
            .map(m -> new ComparableFilm(m.getTitle(), 0.75, "Similar genre and themes"))
            .collect(Collectors.toList());

        EstimatedReach reach = new EstimatedReach(
            "500K - 5M based on genre and genre popularity",
            "200K - 3M depending on language and distribution"
        );

        return new AudienceDnaResult(primary, secondary, psychoTags, comparable, channels, reach);
    }

    // ===== Result Types =====

    public static class AudienceDnaResult {
        private final Audience primaryAudience;
        private final Audience secondaryAudience;
        private final List<String> psychographicTags;
        private final List<ComparableFilm> comparableFilmAudiences;
        private final List<MarketingChannel> marketingChannels;
        private final EstimatedReach estimatedReach;

        public AudienceDnaResult(Audience primaryAudience, Audience secondaryAudience,
                               List<String> psychographicTags, List<ComparableFilm> comparable,
                               List<MarketingChannel> channels, EstimatedReach reach) {
            this.primaryAudience = primaryAudience;
            this.secondaryAudience = secondaryAudience;
            this.psychographicTags = psychographicTags;
            this.comparableFilmAudiences = comparable;
            this.marketingChannels = channels;
            this.estimatedReach = reach;
        }

        public Audience getPrimaryAudience() { return primaryAudience; }
        public Audience getSecondaryAudience() { return secondaryAudience; }
        public List<String> getPsychographicTags() { return psychographicTags; }
        public List<ComparableFilm> getComparableFilmAudiences() { return comparableFilmAudiences; }
        public List<MarketingChannel> getMarketingChannels() { return marketingChannels; }
        public EstimatedReach getEstimatedReach() { return estimatedReach; }
    }

    public static class Audience {
        private final String ageRange;
        private final List<String> interests;
        private final List<String> platforms;
        private final String viewingHabits;
        private final String psychographicProfile;

        public Audience(String ageRange, List<String> interests, List<String> platforms,
                       String viewingHabits, String psychographicProfile) {
            this.ageRange = ageRange;
            this.interests = interests;
            this.platforms = platforms;
            this.viewingHabits = viewingHabits;
            this.psychographicProfile = psychographicProfile;
        }

        public String getAgeRange() { return ageRange; }
        public List<String> getInterests() { return interests; }
        public List<String> getPlatforms() { return platforms; }
        public String getViewingHabits() { return viewingHabits; }
        public String getPsychographicProfile() { return psychographicProfile; }
    }

    public static class ComparableFilm {
        private final String filmTitle;
        private final double overlap;
        private final String reason;

        public ComparableFilm(String filmTitle, double overlap, String reason) {
            this.filmTitle = filmTitle;
            this.overlap = overlap;
            this.reason = reason;
        }

        public String getFilmTitle() { return filmTitle; }
        public double getOverlap() { return overlap; }
        public String getReason() { return reason; }
    }

    public static class MarketingChannel {
        private final String channel;
        private final double effectiveness;
        private final String reasoning;

        public MarketingChannel(String channel, double effectiveness, String reasoning) {
            this.channel = channel;
            this.effectiveness = effectiveness;
            this.reasoning = reasoning;
        }

        public String getChannel() { return channel; }
        public double getEffectiveness() { return effectiveness; }
        public String getReasoning() { return reasoning; }
    }

    public static class EstimatedReach {
        private final String domestic;
        private final String international;

        public EstimatedReach(String domestic, String international) {
            this.domestic = domestic;
            this.international = international;
        }

        public String getDomestic() { return domestic; }
        public String getInternational() { return international; }
    }
}
