package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.FanFavorite;
import com.mopo.entity.Movie;
import com.mopo.entity.User;
import com.mopo.repository.FanActivityRepository;
import com.mopo.repository.FanFavoriteRepository;
import com.mopo.repository.FanWatchlistRepository;
import com.mopo.repository.MovieRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.stream.Collectors;

/**
 * AI-powered movie recommendation engine for B2C fans.
 * Combines content-based filtering (genre, language, director similarity)
 * with Claude AI analysis for personalized "Because you liked X" sections.
 */
@Service
public class RecommendationService {

    private static final Logger log = LoggerFactory.getLogger(RecommendationService.class);
    private static final int MAX_RECOMMENDATIONS = 10;
    private static final int MAX_BECAUSE_SOURCES = 3;

    private final MovieRepository movieRepository;
    private final FanFavoriteRepository fanFavoriteRepository;
    private final FanWatchlistRepository fanWatchlistRepository;
    private final FanActivityRepository fanActivityRepository;
    private final AiProviderService aiProviderService;
    private final ObjectMapper objectMapper;

    public RecommendationService(MovieRepository movieRepository,
                                  FanFavoriteRepository fanFavoriteRepository,
                                  FanWatchlistRepository fanWatchlistRepository,
                                  FanActivityRepository fanActivityRepository,
                                  AiProviderService aiProviderService,
                                  ObjectMapper objectMapper) {
        this.movieRepository = movieRepository;
        this.fanFavoriteRepository = fanFavoriteRepository;
        this.fanWatchlistRepository = fanWatchlistRepository;
        this.fanActivityRepository = fanActivityRepository;
        this.aiProviderService = aiProviderService;
        this.objectMapper = objectMapper;
    }

    /**
     * Get personalized movie recommendations for a fan.
     * Combines content-based filtering with optional AI ranking.
     */
    public List<Movie> getRecommendations(User user) {
        if (user == null) return List.of();

        List<FanFavorite> favorites = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId());
        Set<Long> excludeIds = new HashSet<>();

        // Exclude movies the user has already favorited or interacted with
        favorites.forEach(f -> excludeIds.add(f.getMovie().getId()));
        fanWatchlistRepository.findByUserIdOrderByAddedAtDesc(user.getId())
                .forEach(w -> excludeIds.add(w.getMovie().getId()));

        if (favorites.isEmpty()) {
            return getPopularMovies(excludeIds);
        }

        // Content-based: find movies matching favorite genres and languages
        Set<Movie> candidates = new LinkedHashSet<>();
        for (FanFavorite fav : favorites) {
            Movie liked = fav.getMovie();
            if (liked.getGenre() != null) {
                for (String genre : liked.getGenre().split(",")) {
                    String g = genre.trim();
                    if (!g.isEmpty()) {
                        movieRepository.findByGenreContainingAndIdNot(g, liked.getId())
                                .stream()
                                .filter(m -> !excludeIds.contains(m.getId()))
                                .forEach(candidates::add);
                    }
                }
            }
            if (liked.getLanguage() != null) {
                movieRepository.findByLanguageAndIdNot(liked.getLanguage(), liked.getId())
                        .stream()
                        .filter(m -> !excludeIds.contains(m.getId()))
                        .forEach(candidates::add);
            }
        }

        List<Movie> recommendations = new ArrayList<>(candidates);

        // Try AI ranking if Claude is available
        if (!recommendations.isEmpty()) {
            recommendations = tryAiRanking(favorites, recommendations);
        }

        // Fill with popular movies if not enough candidates
        if (recommendations.size() < MAX_RECOMMENDATIONS) {
            Set<Long> allExcluded = new HashSet<>(excludeIds);
            recommendations.forEach(m -> allExcluded.add(m.getId()));

            List<Movie> popular = getPopularMovies(allExcluded);
            for (Movie m : popular) {
                if (recommendations.size() >= MAX_RECOMMENDATIONS) break;
                recommendations.add(m);
            }
        }

        return recommendations.stream().limit(MAX_RECOMMENDATIONS).toList();
    }

    /**
     * Build "Because you liked [Movie]" sections.
     * Returns a map from source movie → list of similar movies.
     */
    public Map<Movie, List<Movie>> getBecauseYouLiked(User user) {
        if (user == null) return Map.of();

        List<FanFavorite> favorites = fanFavoriteRepository.findByUserIdOrderByFavoritedAtDesc(user.getId());
        if (favorites.isEmpty()) return Map.of();

        Map<Movie, List<Movie>> result = new LinkedHashMap<>();
        Set<Long> allFavoriteIds = favorites.stream()
                .map(f -> f.getMovie().getId())
                .collect(Collectors.toSet());

        int count = 0;
        for (FanFavorite fav : favorites) {
            if (count >= MAX_BECAUSE_SOURCES) break;

            Movie source = fav.getMovie();
            List<Movie> similar = findSimilarMovies(source, allFavoriteIds);

            if (!similar.isEmpty()) {
                result.put(source, similar);
                count++;
            }
        }

        return result;
    }

    /**
     * Find movies similar to a given movie, for "Because you liked X" sections.
     *
     * Same rules as the detail-page Similar finder (NB-8, fixed Dec 7, 2026):
     * the old version matched the primary genre with NO language constraint
     * and returned the union in insertion order, so a Telugu favorite's
     * "Because you liked" section filled with foreign dramas and the same
     * junk 10.0-rated titles for every movie.
     *
     * New rules:
     *  1. Same language is a HARD filter: a candidate must share at least
     *     one language token with the source (comma-separated language
     *     field, case-insensitive). Multi-language sources (e.g.
     *     "English, Telugu") match on any token.
     *  2. Ranked by real similarity: +2 per shared genre, +3 same director.
     *  3. Ties break by popularity, then rating — never by raw rating
     *     first, which lets 1-vote 10.0 junk dominate.
     *  4. Same-language backfill: candidates with no shared genre still
     *     qualify (score 0), so a genre-less source still gets same-language
     *     titles by popularity instead of an empty or foreign list.
     *  A source with no language recorded degrades to genre-only matching.
     *  Returns at most 6, matching the previous per-section size.
     */
    List<Movie> findSimilarMovies(Movie source, Set<Long> excludeIds) {
        Set<String> sourceLangs = tokensLower(source.getLanguage());
        Set<String> sourceGenres = tokensLower(source.getGenre());
        String sourceDirector = source.getDirector() == null ? "" : source.getDirector().trim();

        // Candidate pool: genre matches (any language — filtered below),
        // every same-language movie (backfill + genre-less sources), and
        // same-director movies.
        Set<Movie> candidates = new LinkedHashSet<>();
        for (String genre : sourceGenres) {
            movieRepository.findByGenreContainingAndIdNot(genre, source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }
        for (String lang : sourceLangs) {
            movieRepository.findByLanguageContainingAndIdNot(lang, source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }
        if (!sourceDirector.isEmpty()) {
            movieRepository.findByDirectorAndIdNot(source.getDirector(), source.getId())
                    .stream()
                    .filter(m -> !excludeIds.contains(m.getId()))
                    .forEach(candidates::add);
        }

        List<ScoredMovie> scored = new ArrayList<>();
        for (Movie m : candidates) {
            // Hard language filter: never return a foreign-language title,
            // whatever its rating. Skipped only when the source itself has
            // no language recorded.
            if (!sourceLangs.isEmpty()
                    && Collections.disjoint(tokensLower(m.getLanguage()), sourceLangs)) {
                continue;
            }
            int score = 0;
            for (String g : tokensLower(m.getGenre())) {
                if (sourceGenres.contains(g)) score += 2;
            }
            if (!sourceDirector.isEmpty() && sourceDirector.equalsIgnoreCase(
                    m.getDirector() == null ? "" : m.getDirector().trim())) {
                score += 3;
            }
            scored.add(new ScoredMovie(m, score));
        }

        scored.sort((a, b) -> {
            int cmp = Integer.compare(b.score(), a.score());
            if (cmp != 0) return cmp;
            cmp = Double.compare(popularityOf(b.movie()), popularityOf(a.movie()));
            if (cmp != 0) return cmp;
            cmp = Double.compare(ratingOf(b.movie()), ratingOf(a.movie()));
            if (cmp != 0) return cmp;
            return Long.compare(a.movie().getId(), b.movie().getId());
        });

        return scored.stream()
                .limit(6)
                .map(ScoredMovie::movie)
                .toList();
    }

    /** One scored candidate for the similarity ranking above. */
    private record ScoredMovie(Movie movie, int score) {
    }

    /** Comma-separated field ("Action, Drama" / "English, Telugu") as a
     * lower-cased token set. The junk literal "None" (TMDB import artefact)
     * is dropped so genre-less rows never "match" each other.
     * (Same helper as RecommendationApiController's NB-8 finder — the
     * controller's copy is private, so this one is duplicated here rather
     * than refactoring the live-verified controller.) */
    private static Set<String> tokensLower(String csv) {
        if (csv == null) return Set.of();
        return Arrays.stream(csv.split(","))
                .map(String::trim)
                .filter(s -> !s.isEmpty() && !s.equalsIgnoreCase("None"))
                .map(String::toLowerCase)
                .collect(Collectors.toCollection(LinkedHashSet::new));
    }

    private static double popularityOf(Movie m) {
        return m.getPopularity() != null ? m.getPopularity() : 0.0;
    }

    private static double ratingOf(Movie m) {
        return m.getTmdbRating() != null ? m.getTmdbRating() : 0.0;
    }

    /**
     * Try to use Claude to rank recommendations by relevance to user preferences.
     * Falls back to the original order if AI is unavailable.
     */
    List<Movie> tryAiRanking(List<FanFavorite> favorites, List<Movie> candidates) {
        String systemPrompt = """
            You are a movie recommendation engine. Given a user's favorite movies and a list of candidate
            movies, rank the candidates by how well they match the user's taste. Consider genre overlap,
            language preference, director style, and thematic similarity.
            
            Respond ONLY with a JSON array of movie IDs in ranked order (best first).
            Example: [5, 3, 8, 1, 7]
            """;

        StringBuilder userMessage = new StringBuilder("User's favorite movies:\n");
        for (FanFavorite fav : favorites) {
            Movie m = fav.getMovie();
            userMessage.append(String.format("- %s (Genre: %s, Language: %s, Director: %s)\n",
                    m.getTitle(), m.getGenre(), m.getLanguage(), m.getDirector()));
        }

        userMessage.append("\nCandidate movies to rank:\n");
        for (Movie m : candidates) {
            userMessage.append(String.format("- ID %d: %s (Genre: %s, Language: %s, Director: %s)\n",
                    m.getId(), m.getTitle(), m.getGenre(), m.getLanguage(), m.getDirector()));
        }

        try {
            Optional<String> response = aiProviderService.sendMessage(systemPrompt, userMessage.toString());
            if (response.isPresent()) {
                String cleaned = response.get().trim();
                int start = cleaned.indexOf('[');
                int end = cleaned.lastIndexOf(']');
                if (start >= 0 && end > start) {
                    cleaned = cleaned.substring(start, end + 1);
                }

                JsonNode array = objectMapper.readTree(cleaned);
                if (array.isArray()) {
                    Map<Long, Movie> candidateMap = candidates.stream()
                            .collect(Collectors.toMap(Movie::getId, m -> m, (a, b) -> a));

                    List<Movie> ranked = new ArrayList<>();
                    for (JsonNode node : array) {
                        long id = node.asLong();
                        Movie m = candidateMap.remove(id);
                        if (m != null) ranked.add(m);
                    }
                    ranked.addAll(candidateMap.values());
                    return ranked;
                }
            }
        } catch (Exception e) {
            log.warn("AI ranking failed, using default order: {}", e.getMessage());
        }

        return candidates;
    }

    private List<Movie> getPopularMovies(Set<Long> excludeIds) {
        if (excludeIds.isEmpty()) {
            return movieRepository.findAllByPopularity().stream()
                    .limit(MAX_RECOMMENDATIONS).toList();
        }
        return movieRepository.findTopMoviesExcluding(new ArrayList<>(excludeIds))
                .stream().limit(MAX_RECOMMENDATIONS).toList();
    }
}
