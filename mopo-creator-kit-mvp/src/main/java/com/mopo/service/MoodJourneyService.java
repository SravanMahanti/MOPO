package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.MoodJourney;
import com.mopo.entity.Movie;
import com.mopo.repository.MoodJourneyRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * AI Mood Journey Engine: generates personalized 3-5 film journeys based on user mood.
 * Uses AI to create emotional arc explanations, falls back to keyword-based heuristic matching.
 */
@Service
public class MoodJourneyService {

    private static final Logger log = LoggerFactory.getLogger(MoodJourneyService.class);

    private final AiProviderService aiProviderService;
    private final MoodJourneyRepository moodJourneyRepository;
    private final MovieRepository movieRepository;
    private final ObjectMapper objectMapper;

    private static final Map<String, List<String>> MOOD_GENRE_MAP = Map.ofEntries(
            Map.entry("sad", Arrays.asList("drama", "romance")),
            Map.entry("lonely", Arrays.asList("drama", "romance")),
            Map.entry("melancholy", Arrays.asList("drama", "indie")),
            Map.entry("anxious", Arrays.asList("comedy", "animation")),
            Map.entry("stressed", Arrays.asList("comedy", "family")),
            Map.entry("calm", Arrays.asList("drama", "indie")),
            Map.entry("excited", Arrays.asList("action", "thriller", "adventure")),
            Map.entry("energetic", Arrays.asList("action", "comedy")),
            Map.entry("bored", Arrays.asList("thriller", "mystery", "sci-fi")),
            Map.entry("happy", Arrays.asList("comedy", "family", "animation")),
            Map.entry("inspired", Arrays.asList("biography", "drama", "documentary")),
            Map.entry("scared", Arrays.asList("horror", "thriller")),
            Map.entry("romantic", Arrays.asList("romance", "drama"))
    );

    public MoodJourneyService(AiProviderService aiProviderService,
                              MoodJourneyRepository moodJourneyRepository,
                              MovieRepository movieRepository,
                              ObjectMapper objectMapper) {
        this.aiProviderService = aiProviderService;
        this.moodJourneyRepository = moodJourneyRepository;
        this.movieRepository = movieRepository;
        this.objectMapper = objectMapper;
    }

    /**
     * Generate a 3-5 film journey based on user's mood description.
     * Returns a journey with movies, emotional roles, and explanations.
     */
    public MoodJourney generateJourney(String moodDescription, Long userId) {
        try {
            Optional<String> aiResponse = generateJourneyWithAi(moodDescription);

            if (aiResponse.isPresent()) {
                return parseAiJourneyResponse(aiResponse.get(), moodDescription, userId);
            }

            log.info("AI journey generation failed; using heuristic fallback for mood: {}", moodDescription);
            return generateHeuristicJourney(moodDescription, userId);
        } catch (Exception e) {
            log.error("Error generating mood journey: {}", e.getMessage(), e);
            return generateHeuristicJourney(moodDescription, userId);
        }
    }

    /**
     * Attempt to generate journey using AI (CHEAP tier).
     */
    private Optional<String> generateJourneyWithAi(String moodDescription) {
        String systemPrompt = """
                You are a film therapist and mood curator. Generate a 3-5 film emotional journey for someone feeling a specific mood.
                Your response MUST be valid JSON with this exact structure:
                {
                  "films": [
                    {
                      "title": "movie title",
                      "reason": "why this movie helps with this mood",
                      "emotionalRole": "catharsis|comfort|uplift|validation|perspective"
                    }
                  ],
                  "arcExplanation": "overall emotional arc of the journey"
                }""";

        String userMessage = String.format("""
                User is feeling: "%s"

                Create a film journey that helps them through this emotional state.
                Include 3-5 movies with specific emotional roles.
                Start with acknowledgment, move toward perspective or uplift.""", moodDescription);

        return aiProviderService.sendMessageCheap(systemPrompt, userMessage);
    }

    /**
     * Parse AI response and match movies from database.
     */
    private MoodJourney parseAiJourneyResponse(String aiResponse, String moodDescription, Long userId) {
        try {
            var journeyData = objectMapper.readValue(aiResponse, Map.class);
            List<Map<String, Object>> films = (List<Map<String, Object>>) journeyData.get("films");
            String arcExplanation = (String) journeyData.get("arcExplanation");

            List<Map<String, Object>> journeyFilms = new ArrayList<>();
            int orderIndex = 0;
            Set<Long> seenMovieIds = new HashSet<>();

            for (Map<String, Object> film : films) {
                String title = (String) film.get("title");
                String reason = (String) film.get("reason");
                String emotionalRole = (String) film.get("emotionalRole");

                Optional<Movie> movieOpt = movieRepository.findFirstByTitleOrderByIdAsc(title);
                if (movieOpt.isPresent()) {
                    Movie movie = movieOpt.get();
                    if (seenMovieIds.add(movie.getId())) {
                        journeyFilms.add(Map.of(
                                "movieId", movie.getId(),
                                "title", movie.getTitle(),
                                "reason", reason,
                                "emotionalRole", emotionalRole,
                                "orderIndex", orderIndex++
                        ));
                    }
                }
            }

            if (!journeyFilms.isEmpty()) {
                MoodJourney journey = new MoodJourney();
                journey.setUserId(userId);
                journey.setMoodDescription(moodDescription);
                journey.setFilmCount(journeyFilms.size());
                journey.setCreatedAt(LocalDateTime.now());

                try {
                    String journeyJson = objectMapper.writeValueAsString(journeyFilms);
                    journey.setJourneyJson(journeyJson);
                } catch (Exception e) {
                    log.error("Error serializing journey JSON: {}", e.getMessage());
                }

                return moodJourneyRepository.save(journey);
            }
        } catch (Exception e) {
            log.error("Error parsing AI journey response: {}", e.getMessage());
        }

        return null;
    }

    /**
     * Heuristic fallback: keyword-based mood → genre matching.
     * Searches database for top-rated movies in matched genres.
     */
    private MoodJourney generateHeuristicJourney(String moodDescription, Long userId) {
        String lowerMood = moodDescription.toLowerCase();

        List<String> matchedGenres = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : MOOD_GENRE_MAP.entrySet()) {
            if (lowerMood.contains(entry.getKey())) {
                matchedGenres.addAll(entry.getValue());
            }
        }

        if (matchedGenres.isEmpty()) {
            matchedGenres = List.of("drama", "comedy");
        }

        List<Map<String, Object>> journeyFilms = new ArrayList<>();
        AtomicInteger orderIndex = new AtomicInteger(0);
        Set<Long> seenMovieIds = new HashSet<>();

        for (String genre : matchedGenres) {
            if (journeyFilms.size() >= 5) {
                break;
            }
            List<Movie> genreMovies = movieRepository.findByGenreContainingIgnoreCase(genre);

            genreMovies.stream()
                    .filter(m -> m.getTmdbRating() != null && m.getTmdbRating() > 6.5)
                    .sorted((a, b) -> Double.compare(b.getTmdbRating(), a.getTmdbRating()))
                    .filter(m -> seenMovieIds.add(m.getId()))
                    .findFirst()
                    .ifPresent(movie -> journeyFilms.add(Map.of(
                            "movieId", movie.getId(),
                            "title", movie.getTitle(),
                            "reason", String.format("A %s film that resonates with your mood", genre),
                            "emotionalRole", mapGenreToEmotionalRole(genre),
                            "orderIndex", orderIndex.getAndIncrement()
                    )));
        }

        // Ensure we have 3-5 movies; fill gaps with top-rated movies
        if (journeyFilms.size() < 3) {
            List<Movie> topMovies = movieRepository.findAllByPopularity().stream()
                    .filter(m -> m.getTmdbRating() != null && m.getTmdbRating() > 7.0)
                    .filter(m -> seenMovieIds.add(m.getId()))
                    .limit(Math.max(0, 5 - journeyFilms.size()))
                    .toList();

            for (Movie movie : topMovies) {
                journeyFilms.add(Map.of(
                        "movieId", movie.getId(),
                        "title", movie.getTitle(),
                        "reason", "A highly-rated film for your emotional journey",
                        "emotionalRole", "perspective",
                        "orderIndex", orderIndex.getAndIncrement()
                ));
            }
        }

        MoodJourney journey = new MoodJourney();
        journey.setUserId(userId);
        journey.setMoodDescription(moodDescription);
        journey.setFilmCount(journeyFilms.size());
        journey.setCreatedAt(LocalDateTime.now());

        try {
            String journeyJson = objectMapper.writeValueAsString(journeyFilms);
            journey.setJourneyJson(journeyJson);
        } catch (Exception e) {
            log.error("Error serializing heuristic journey JSON: {}", e.getMessage());
        }

        return moodJourneyRepository.save(journey);
    }

    /**
     * Map genre to emotional role for heuristic fallback.
     */
    private String mapGenreToEmotionalRole(String genre) {
        return switch (genre.toLowerCase()) {
            case "drama" -> "catharsis";
            case "comedy", "family" -> "comfort";
            case "action", "thriller" -> "uplift";
            case "romance" -> "validation";
            default -> "perspective";
        };
    }

    /**
     * Retrieve user's past journeys ordered by creation date.
     */
    public List<MoodJourney> getUserJourneys(Long userId) {
        return moodJourneyRepository.findByUserIdOrderByCreatedAtDesc(userId);
    }
}
