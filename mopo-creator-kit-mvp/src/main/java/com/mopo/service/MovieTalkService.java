package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.MovieRating;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.MovieRatingRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.*;

@Service
public class MovieTalkService {

    private static final Logger logger = LoggerFactory.getLogger(MovieTalkService.class);

    private final MovieRatingRepository movieRatingRepository;
    private final MovieRepository movieRepository;
    private final TmdbService tmdbService;
    private final OmdbService omdbService;
    private final TwitterService twitterService;
    private final SocialSentimentService socialSentimentService;

    public MovieTalkService(MovieRatingRepository movieRatingRepository,
                            MovieRepository movieRepository,
                            TmdbService tmdbService,
                            OmdbService omdbService,
                            TwitterService twitterService,
                            SocialSentimentService socialSentimentService) {
        this.movieRatingRepository = movieRatingRepository;
        this.movieRepository = movieRepository;
        this.tmdbService = tmdbService;
        this.omdbService = omdbService;
        this.twitterService = twitterService;
        this.socialSentimentService = socialSentimentService;
    }

    /**
     * Returns true if at least one external API is configured.
     */
    public boolean hasRealApiAccess() {
        return tmdbService.isConfigured() || omdbService.isConfigured() || twitterService.isConfigured();
    }

    /**
     * Fetch and persist ratings from real APIs (TMDB + OMDB + Twitter/X).
     * Falls back to simulated data only when no API keys are configured.
     */
    @Transactional
    public List<MovieRating> fetchMovieRatings(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }

        Movie movie = movieOpt.get();

        if (hasRealApiAccess()) {
            return fetchRealRatings(movie);
        }

        logger.info("No API keys configured — using simulated ratings for '{}'", movie.getTitle());
        return fetchSimulatedRatings(movie);
    }

    private List<MovieRating> fetchRealRatings(Movie movie) {
        List<MovieRating> ratings = new ArrayList<>();

        // 1. TMDB rating (from movie details or stored data)
        if (tmdbService.isConfigured() && movie.getTmdbId() != null) {
            tmdbService.getMovieDetails(movie.getTmdbId()).ifPresent(details -> {
                if (details.voteAverage != null && details.voteAverage > 0) {
                    MovieRating tmdbRating = findOrCreate(movie, "TMDB");
                    tmdbRating.setRating(details.voteAverage);
                    tmdbRating.setOriginalRating(String.format("%.1f/10", details.voteAverage));
                    tmdbRating.setTotalRatings(details.voteCount);
                    tmdbRating.setSourceUrl("https://www.themoviedb.org/movie/" + details.tmdbId);
                    tmdbRating.setSentiment(determineSentiment(details.voteAverage));
                    tmdbRating.setSummary(buildTmdbSummary(details));
                    tmdbRating.setDataSource("LIVE");
                    tmdbRating.setLastUpdatedAt(LocalDateTime.now());
                    ratings.add(movieRatingRepository.save(tmdbRating));
                }
            });
        } else if (movie.getTmdbRating() != null && movie.getTmdbRating() > 0) {
            MovieRating tmdbRating = findOrCreate(movie, "TMDB");
            tmdbRating.setRating(movie.getTmdbRating());
            tmdbRating.setOriginalRating(String.format("%.1f/10", movie.getTmdbRating()));
            tmdbRating.setTotalRatings(movie.getTmdbVoteCount());
            tmdbRating.setSourceUrl(movie.getTmdbId() != null
                    ? "https://www.themoviedb.org/movie/" + movie.getTmdbId() : null);
            tmdbRating.setSentiment(determineSentiment(movie.getTmdbRating()));
            tmdbRating.setSummary("TMDB community rating based on " +
                    (movie.getTmdbVoteCount() != null ? movie.getTmdbVoteCount() : "many") + " votes.");
            tmdbRating.setDataSource("LIVE");
            tmdbRating.setLastUpdatedAt(LocalDateTime.now());
            ratings.add(movieRatingRepository.save(tmdbRating));
        }

        // 2. OMDB ratings (IMDb, Rotten Tomatoes, Metacritic)
        if (omdbService.isConfigured()) {
            Optional<OmdbService.OmdbMovieData> omdbOpt = Optional.empty();

            if (movie.getImdbId() != null && !movie.getImdbId().isBlank()) {
                omdbOpt = omdbService.getByImdbId(movie.getImdbId());
            } else {
                omdbOpt = omdbService.getByTitle(movie.getTitle());
                omdbOpt.ifPresent(data -> {
                    if (data.imdbId != null && movie.getImdbId() == null) {
                        movie.setImdbId(data.imdbId);
                        movieRepository.save(movie);
                    }
                });
            }

            if (omdbOpt.isPresent()) {
                OmdbService.OmdbMovieData omdb = omdbOpt.get();

                for (OmdbService.OmdbRating omdbRating : omdb.getRatings()) {
                    String sourceName = mapOmdbSourceName(omdbRating.getSource());
                    MovieRating rating = findOrCreate(movie, sourceName);

                    rating.setOriginalRating(omdbRating.getValue());
                    rating.setSourceUrl(buildSourceUrl(sourceName, movie, omdb));

                    if (omdbRating.getNormalizedRating() != null) {
                        rating.setRating(Math.round(omdbRating.getNormalizedRating() * 10.0) / 10.0);
                        rating.setSentiment(determineSentiment(omdbRating.getNormalizedRating()));
                    }

                    if ("IMDb".equals(sourceName)) {
                        rating.setTotalRatings(omdb.getImdbVotes());
                        rating.setSummary(buildImdbSummary(omdb));
                    } else if ("Rotten Tomatoes".equals(sourceName)) {
                        rating.setSummary("Rotten Tomatoes critics score: " + omdbRating.getValue());
                    } else if ("Metacritic".equals(sourceName)) {
                        rating.setSummary("Metacritic weighted average from top critics: " + omdbRating.getValue());
                    }

                    rating.setDataSource("LIVE");
                    rating.setLastUpdatedAt(LocalDateTime.now());
                    ratings.add(movieRatingRepository.save(rating));
                }

                if (omdb.getBoxOffice() != null && !"N/A".equals(omdb.getBoxOffice())) {
                    logger.info("Box office for '{}': {}", movie.getTitle(), omdb.getBoxOffice());
                }
                if (omdb.getRated() != null && !"N/A".equals(omdb.getRated()) && movie.getCertification() == null) {
                    movie.setCertification(omdb.getRated());
                    movieRepository.save(movie);
                }
            }
        }

        // 3. Twitter/X social sentiment (real API + LLM analysis)
        fetchTwitterSentiment(movie, ratings);

        if (ratings.isEmpty()) {
            logger.warn("No real ratings fetched for '{}' — APIs may be misconfigured or movie not found",
                    movie.getTitle());
        }

        return ratings;
    }

    /**
     * Fetch real Twitter data and run LLM-powered sentiment analysis.
     * Falls back to mock sentiment data if Twitter API is not configured.
     */
    private void fetchTwitterSentiment(Movie movie, List<MovieRating> ratings) {
        if (!twitterService.isConfigured()) {
            logger.debug("Twitter API not configured; generating mock sentiment for '{}'", movie.getTitle());
            ratings.add(fetchOrUpdateSimulatedRating(movie, "Twitter/X"));
            return;
        }

        try {
            TwitterService.TwitterSearchResult twitterResult = twitterService.searchRecentTweets(movie.getTitle());

            MovieRating twitterRating = findOrCreate(movie, "Twitter/X");
            twitterRating.setSourceUrl("https://twitter.com/search?q=" +
                    movie.getTitle().replace(" ", "%20") + "&f=live");
            twitterRating.setDataSource("LIVE");
            twitterRating.setLastUpdatedAt(LocalDateTime.now());

            if (twitterResult.isEmpty()) {
                twitterRating.setSocialMentions(0L);
                twitterRating.setSummary("No recent tweets found for \"" + movie.getTitle() + "\" in the past 7 days.");
                twitterRating.setSentiment("MIXED");
                twitterRating.setSocialSentiment("No data");
                ratings.add(movieRatingRepository.save(twitterRating));
                return;
            }

            // Populate real metrics from Twitter API
            twitterRating.setSocialMentions((long) twitterResult.getTotalResults());
            twitterRating.setTotalEngagement(twitterResult.getTotalEngagement());
            twitterRating.setTotalLikes(twitterResult.getTotalLikes());
            twitterRating.setTotalRetweets(twitterResult.getTotalRetweets());

            // Determine trending status based on engagement velocity
            boolean isTrending = twitterResult.getTotalResults() > 50
                    || twitterResult.getTotalEngagement() > 1000;
            twitterRating.setIsTrending(isTrending);
            if (isTrending && twitterResult.getTotalEngagement() > 5000) {
                twitterRating.setTrendingRank(1 + (int) (10 - Math.min(9,
                        twitterResult.getTotalEngagement() / 1000)));
            }

            // Run LLM-powered sentiment analysis on the tweet texts
            SocialSentimentService.SentimentAnalysis sentimentAnalysis =
                    socialSentimentService.analyzeSentiment(movie.getTitle(), twitterResult.getTweetTexts());

            if (sentimentAnalysis.isAnalyzed()) {
                twitterRating.setSentiment(sentimentAnalysis.getOverallSentiment());
                twitterRating.setSocialSentiment(sentimentAnalysis.getSentimentLabel());
                twitterRating.setSummary(sentimentAnalysis.getSummary());
                twitterRating.setAiSentimentAnalysis(sentimentAnalysis.getSummary());
                twitterRating.setPositiveSentimentPct(sentimentAnalysis.getPositivePct());
                twitterRating.setNegativeSentimentPct(sentimentAnalysis.getNegativePct());
                twitterRating.setNeutralSentimentPct(sentimentAnalysis.getNeutralPct());
                twitterRating.setKeyThemes(sentimentAnalysis.getKeyThemesAsString());
                twitterRating.setAudienceEnthusiasm(sentimentAnalysis.getAudienceEnthusiasm());
                twitterRating.setControversyLevel(sentimentAnalysis.getControversyLevel());

                if (sentimentAnalysis.getNotableQuotes() != null && !sentimentAnalysis.getNotableQuotes().isEmpty()) {
                    twitterRating.setNotableQuotes(String.join(" | ", sentimentAnalysis.getNotableQuotes()));
                }

                logger.info("AI sentiment analysis for '{}': {} ({}% positive, {} engagement)",
                        movie.getTitle(), sentimentAnalysis.getOverallSentiment(),
                        sentimentAnalysis.getPositivePct(), twitterResult.getTotalEngagement());
            } else {
                // Twitter data is real, but Claude couldn't analyze — provide basic summary
                twitterRating.setSentiment("MIXED");
                twitterRating.setSocialSentiment(twitterResult.getTotalResults() + " tweets found");
                twitterRating.setSummary("Found " + twitterResult.getTotalResults() +
                        " tweets about \"" + movie.getTitle() + "\" with " +
                        twitterResult.getTotalEngagement() + " total engagements. " +
                        "AI sentiment analysis unavailable.");
            }

            ratings.add(movieRatingRepository.save(twitterRating));

        } catch (Exception e) {
            logger.error("Failed to fetch Twitter sentiment for '{}': {}", movie.getTitle(), e.getMessage());
        }
    }

    private MovieRating findOrCreate(Movie movie, String source) {
        return movieRatingRepository.findByMovieAndSource(movie, source)
                .orElseGet(() -> {
                    MovieRating r = new MovieRating();
                    r.setMovie(movie);
                    r.setSource(source);
                    return r;
                });
    }

    private String determineSentiment(Double rating) {
        if (rating == null) return null;
        if (rating >= 7.0) return "POSITIVE";
        if (rating >= 5.0) return "MIXED";
        return "NEGATIVE";
    }

    private String mapOmdbSourceName(String omdbSource) {
        return switch (omdbSource) {
            case "Internet Movie Database" -> "IMDb";
            case "Rotten Tomatoes" -> "Rotten Tomatoes";
            case "Metacritic" -> "Metacritic";
            default -> omdbSource;
        };
    }

    private String buildSourceUrl(String sourceName, Movie movie, OmdbService.OmdbMovieData omdb) {
        return switch (sourceName) {
            case "IMDb" -> omdb.getImdbId() != null
                    ? "https://www.imdb.com/title/" + omdb.getImdbId() + "/" : null;
            case "Rotten Tomatoes" -> "https://www.rottentomatoes.com/search?search=" +
                    movie.getTitle().replace(" ", "+");
            case "Metacritic" -> "https://www.metacritic.com/search/" +
                    movie.getTitle().replace(" ", "+") + "/?category=movie";
            default -> null;
        };
    }

    private String buildTmdbSummary(TmdbService.TmdbMovieDetails details) {
        StringBuilder sb = new StringBuilder();
        sb.append("TMDB community rating");
        if (details.voteCount != null) {
            sb.append(" based on ").append(String.format("%,d", details.voteCount)).append(" votes");
        }
        sb.append(".");
        if (details.tagline != null && !details.tagline.isBlank()) {
            sb.append(" \"").append(details.tagline).append("\"");
        }
        return sb.toString();
    }

    private String buildImdbSummary(OmdbService.OmdbMovieData omdb) {
        StringBuilder sb = new StringBuilder();
        sb.append("IMDb user rating");
        if (omdb.getImdbVotes() != null) {
            sb.append(" based on ").append(String.format("%,d", omdb.getImdbVotes())).append(" votes");
        }
        sb.append(".");
        if (omdb.getAwards() != null && !"N/A".equals(omdb.getAwards())) {
            sb.append(" ").append(omdb.getAwards());
        }
        return sb.toString();
    }

    // ---- Simulated fallback (used when no API keys are configured) ----

    private List<MovieRating> fetchSimulatedRatings(Movie movie) {
        List<MovieRating> ratings = new ArrayList<>();
        ratings.add(fetchOrUpdateSimulatedRating(movie, "IMDb"));
        ratings.add(fetchOrUpdateSimulatedRating(movie, "Rotten Tomatoes"));
        ratings.add(fetchOrUpdateSimulatedRating(movie, "BookMyShow"));
        ratings.add(fetchOrUpdateSimulatedRating(movie, "Google Users"));
        ratings.add(fetchOrUpdateSimulatedRating(movie, "Twitter/X"));
        ratings.add(fetchOrUpdateSimulatedRating(movie, "Letterboxd"));
        return ratings;
    }

    private MovieRating fetchOrUpdateSimulatedRating(Movie movie, String source) {
        MovieRating rating = findOrCreate(movie, source);
        simulateRatingFetch(rating, source);
        rating.setDataSource("SIMULATED");
        rating.setLastUpdatedAt(LocalDateTime.now());
        return movieRatingRepository.save(rating);
    }

    private void simulateRatingFetch(MovieRating rating, String source) {
        Random random = new Random();
        switch (source) {
            case "IMDb" -> {
                double imdbRating = 7.0 + (random.nextDouble() * 2.5);
                rating.setRating(Math.round(imdbRating * 10.0) / 10.0);
                rating.setOriginalRating(String.format("%.1f/10", rating.getRating()));
                rating.setTotalRatings(50000 + random.nextInt(200000));
                rating.setTotalReviews(1000 + random.nextInt(5000));
                rating.setSourceUrl("https://www.imdb.com/title/tt" + (1000000 + random.nextInt(9000000)));
                rating.setSummary("[Simulated] Widely acclaimed for its gripping narrative.");
                rating.setSentiment("POSITIVE");
            }
            case "Rotten Tomatoes" -> {
                int tomatoScore = 70 + random.nextInt(25);
                rating.setRating(tomatoScore / 10.0);
                rating.setOriginalRating(tomatoScore + "%");
                rating.setTotalRatings(100 + random.nextInt(200));
                rating.setTotalReviews(50 + random.nextInt(150));
                rating.setSourceUrl("https://www.rottentomatoes.com/m/" +
                        rating.getMovie().getTitle().toLowerCase().replace(" ", "_"));
                rating.setSummary("[Simulated] Critics praise the film's visual spectacle.");
                rating.setSentiment(tomatoScore >= 80 ? "POSITIVE" : "MIXED");
            }
            case "BookMyShow" -> {
                double bmsRating = 7.5 + (random.nextDouble() * 2.0);
                rating.setRating(Math.round(bmsRating * 10.0) / 10.0);
                rating.setOriginalRating(String.format("%.1f/10", rating.getRating()));
                rating.setTotalRatings(10000 + random.nextInt(100000));
                rating.setTotalReviews(500 + random.nextInt(2000));
                rating.setSourceUrl("https://in.bookmyshow.com/movies/" +
                        rating.getMovie().getTitle().toLowerCase().replace(" ", "-"));
                rating.setSummary("[Simulated] Audience loves the entertainment value.");
                rating.setSentiment("POSITIVE");
            }
            case "Google Users" -> {
                double googleRating = 4.0 + (random.nextDouble() * 0.8);
                rating.setRating(googleRating * 2);
                rating.setOriginalRating(String.format("%.1f/5", googleRating));
                rating.setTotalRatings(5000 + random.nextInt(50000));
                rating.setSourceUrl("https://www.google.com/search?q=" +
                        rating.getMovie().getTitle().replace(" ", "+"));
                rating.setSummary("[Simulated] Google users rate this movie highly.");
                rating.setSentiment("POSITIVE");
            }
            case "Twitter/X" -> {
                rating.setRating(null);
                rating.setSocialMentions(10000L + random.nextInt(90000));
                rating.setSourceUrl("https://twitter.com/search?q=" +
                        rating.getMovie().getTitle().replace(" ", "%20"));
                rating.setSocialSentiment("[Simulated] 85% Positive");
                rating.setIsTrending(random.nextBoolean());
                if (Boolean.TRUE.equals(rating.getIsTrending())) {
                    rating.setTrendingRank(1 + random.nextInt(10));
                }
                rating.setSentiment("POSITIVE");
                rating.setPositiveSentimentPct(75 + random.nextInt(20));
                rating.setNegativeSentimentPct(5 + random.nextInt(10));
                rating.setNeutralSentimentPct(
                        100 - rating.getPositiveSentimentPct() - rating.getNegativeSentimentPct());
                rating.setKeyThemes("[Simulated] acting, visuals, storyline, music, direction");
                rating.setAudienceEnthusiasm("HIGH");
                rating.setControversyLevel("NONE");
                rating.setTotalEngagement(5000L + random.nextInt(45000));
                rating.setTotalLikes(3000L + random.nextInt(30000));
                rating.setTotalRetweets(1000L + random.nextInt(10000));
                rating.setSummary("[Simulated] Trending with " + rating.getSocialMentions() +
                        " mentions. Audience reception is overwhelmingly positive with fans praising " +
                        "the performances and visual spectacle.");
            }
            case "Letterboxd" -> {
                double lbRating = 3.5 + (random.nextDouble() * 1.0);
                rating.setRating(lbRating * 2);
                rating.setOriginalRating(String.format("%.1f/5", lbRating));
                rating.setTotalRatings(2000 + random.nextInt(10000));
                rating.setTotalReviews(200 + random.nextInt(800));
                rating.setSourceUrl("https://letterboxd.com/film/" +
                        rating.getMovie().getTitle().toLowerCase().replace(" ", "-"));
                rating.setSummary("[Simulated] Film enthusiasts appreciate the artistic merit.");
                rating.setSentiment(lbRating >= 4.0 ? "POSITIVE" : "MIXED");
            }
        }
    }

    // ---- Existing query methods (unchanged API) ----

    public List<MovieRating> getRatingsForMovie(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }
        return movieRatingRepository.findByMovieOrderByRatingDesc(movieOpt.get());
    }

    public Map<String, Object> getMovieTalkSummary(Long movieId) {
        Map<String, Object> summary = new HashMap<>();

        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return summary;
        }

        Movie movie = movieOpt.get();
        List<MovieRating> ratings = movieRatingRepository.findByMovieOrderByRatingDesc(movie);

        summary.put("movie", movie);
        summary.put("ratings", ratings);
        summary.put("dataSource", hasRealApiAccess() ? "LIVE" : "SIMULATED");

        Double avgRating = movieRatingRepository.getAverageRatingByMovie(movie);
        summary.put("averageRating", avgRating != null ? Math.round(avgRating * 10.0) / 10.0 : 0.0);

        long positiveCount = ratings.stream().filter(r -> "POSITIVE".equals(r.getSentiment())).count();
        long totalWithSentiment = ratings.stream().filter(r -> r.getSentiment() != null).count();

        if (totalWithSentiment > 0) {
            double positivePercentage = (positiveCount * 100.0) / totalWithSentiment;
            if (positivePercentage >= 70) {
                summary.put("overallSentiment", "POSITIVE");
                summary.put("sentimentLabel", "Excellent Reception");
            } else if (positivePercentage >= 50) {
                summary.put("overallSentiment", "MIXED");
                summary.put("sentimentLabel", "Mixed Reception");
            } else {
                summary.put("overallSentiment", "NEGATIVE");
                summary.put("sentimentLabel", "Below Expectations");
            }
            summary.put("positivePercentage", Math.round(positivePercentage));
        }

        long totalMentions = ratings.stream()
                .filter(r -> r.getSocialMentions() != null)
                .mapToLong(MovieRating::getSocialMentions)
                .sum();
        summary.put("totalSocialMentions", totalMentions);

        boolean isTrending = ratings.stream().anyMatch(r -> Boolean.TRUE.equals(r.getIsTrending()));
        summary.put("isTrending", isTrending);

        ratings.stream()
                .filter(r -> r.getRating() != null)
                .max(Comparator.comparing(MovieRating::getRating))
                .ifPresent(best -> {
                    summary.put("bestRatingSource", best.getSource());
                    summary.put("bestRating", best.getOriginalRating());
                });

        // Include Twitter/X AI sentiment analysis in summary if available
        ratings.stream()
                .filter(r -> "Twitter/X".equals(r.getSource()))
                .findFirst()
                .ifPresent(twitter -> {
                    summary.put("twitterMentions", twitter.getSocialMentions());
                    summary.put("twitterSentiment", twitter.getSocialSentiment());
                    summary.put("twitterSummary", twitter.getAiSentimentAnalysis());
                    summary.put("twitterPositivePct", twitter.getPositiveSentimentPct());
                    summary.put("twitterNegativePct", twitter.getNegativeSentimentPct());
                    summary.put("twitterNeutralPct", twitter.getNeutralSentimentPct());
                    summary.put("twitterKeyThemes", twitter.getKeyThemes());
                    summary.put("twitterAudienceEnthusiasm", twitter.getAudienceEnthusiasm());
                    summary.put("twitterControversyLevel", twitter.getControversyLevel());
                    summary.put("twitterNotableQuotes", twitter.getNotableQuotes());
                    summary.put("twitterTotalEngagement", twitter.getTotalEngagement());
                    summary.put("twitterTotalLikes", twitter.getTotalLikes());
                    summary.put("twitterTotalRetweets", twitter.getTotalRetweets());
                    summary.put("twitterDataSource", twitter.getDataSource());
                    summary.put("hasTwitterData", true);
                });

        return summary;
    }

    @Transactional
    public void refreshRatings(Long movieId) {
        fetchMovieRatings(movieId);
    }
}
