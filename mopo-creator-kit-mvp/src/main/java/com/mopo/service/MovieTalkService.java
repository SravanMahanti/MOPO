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

    public MovieTalkService(MovieRatingRepository movieRatingRepository, MovieRepository movieRepository) {
        this.movieRatingRepository = movieRatingRepository;
        this.movieRepository = movieRepository;
    }

    /**
     * Fetch and aggregate ratings from various sources
     * In production, this would call actual APIs (IMDb, Rotten Tomatoes, etc.)
     * For demo, we simulate the ratings
     */
    @Transactional
    public List<MovieRating> fetchMovieRatings(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }

        Movie movie = movieOpt.get();
        List<MovieRating> ratings = new ArrayList<>();

        // Check existing ratings and update or create new ones
        ratings.add(fetchOrUpdateRating(movie, "IMDb"));
        ratings.add(fetchOrUpdateRating(movie, "Rotten Tomatoes"));
        ratings.add(fetchOrUpdateRating(movie, "BookMyShow"));
        ratings.add(fetchOrUpdateRating(movie, "Google Users"));
        ratings.add(fetchOrUpdateRating(movie, "Twitter"));
        ratings.add(fetchOrUpdateRating(movie, "Letterboxd"));

        return ratings;
    }

    private MovieRating fetchOrUpdateRating(Movie movie, String source) {
        Optional<MovieRating> existingRating = movieRatingRepository.findByMovieAndSource(movie, source);
        
        MovieRating rating;
        if (existingRating.isPresent()) {
            rating = existingRating.get();
        } else {
            rating = new MovieRating();
            rating.setMovie(movie);
            rating.setSource(source);
        }

        // Simulate fetching ratings - In production, call actual APIs
        simulateRatingFetch(rating, source);
        rating.setLastUpdatedAt(LocalDateTime.now());
        
        return movieRatingRepository.save(rating);
    }

    /**
     * Simulates fetching ratings from various sources
     * In production, replace with actual API calls
     */
    private void simulateRatingFetch(MovieRating rating, String source) {
        Random random = new Random();
        
        switch (source) {
            case "IMDb":
                double imdbRating = 7.0 + (random.nextDouble() * 2.5); // 7.0 - 9.5
                rating.setRating(Math.round(imdbRating * 10.0) / 10.0);
                rating.setOriginalRating(String.format("%.1f/10", rating.getRating()));
                rating.setTotalRatings(50000 + random.nextInt(200000));
                rating.setTotalReviews(1000 + random.nextInt(5000));
                rating.setSourceUrl("https://www.imdb.com/title/tt" + (1000000 + random.nextInt(9000000)));
                rating.setSummary("Widely acclaimed for its gripping narrative and stellar performances. Critics highlight the direction and cinematography.");
                rating.setSentiment("POSITIVE");
                break;
                
            case "Rotten Tomatoes":
                int tomatoScore = 70 + random.nextInt(25);
                rating.setRating(tomatoScore / 10.0);
                rating.setOriginalRating(tomatoScore + "%");
                rating.setTotalRatings(100 + random.nextInt(200));
                rating.setTotalReviews(50 + random.nextInt(150));
                rating.setSourceUrl("https://www.rottentomatoes.com/m/" + rating.getMovie().getTitle().toLowerCase().replace(" ", "_"));
                rating.setSummary("Critics praise the film's visual spectacle and emotional depth. A certified fresh rating.");
                rating.setSentiment(tomatoScore >= 80 ? "POSITIVE" : "MIXED");
                break;
                
            case "BookMyShow":
                double bmsRating = 7.5 + (random.nextDouble() * 2.0);
                rating.setRating(Math.round(bmsRating * 10.0) / 10.0);
                rating.setOriginalRating(String.format("%.1f/10", rating.getRating()));
                rating.setTotalRatings(10000 + random.nextInt(100000));
                rating.setTotalReviews(500 + random.nextInt(2000));
                rating.setSourceUrl("https://in.bookmyshow.com/movies/" + rating.getMovie().getTitle().toLowerCase().replace(" ", "-"));
                rating.setSummary("Audience loves the entertainment value. Mass appeal with strong emotional connect.");
                rating.setSentiment("POSITIVE");
                break;
                
            case "Google Users":
                double googleRating = 4.0 + (random.nextDouble() * 0.8);
                rating.setRating(googleRating * 2); // Convert 5-star to 10-point
                rating.setOriginalRating(String.format("%.1f/5", googleRating));
                rating.setTotalRatings(5000 + random.nextInt(50000));
                rating.setSourceUrl("https://www.google.com/search?q=" + rating.getMovie().getTitle().replace(" ", "+"));
                rating.setSummary("Google users rate this movie highly. Strong word of mouth across regions.");
                rating.setSentiment("POSITIVE");
                break;
                
            case "Twitter":
                rating.setRating(null); // Twitter doesn't have traditional ratings
                rating.setSocialMentions(10000L + random.nextInt(90000));
                rating.setSourceUrl("https://twitter.com/search?q=" + rating.getMovie().getTitle().replace(" ", "%20"));
                rating.setSummary("#" + rating.getMovie().getTitle().replace(" ", "") + " trending with " + 
                                 rating.getSocialMentions() + " mentions. Overall sentiment is overwhelmingly positive.");
                rating.setSocialSentiment("85% Positive");
                rating.setIsTrending(random.nextBoolean());
                if (rating.getIsTrending()) {
                    rating.setTrendingRank(1 + random.nextInt(10));
                }
                rating.setSentiment("POSITIVE");
                break;
                
            case "Letterboxd":
                double lbRating = 3.5 + (random.nextDouble() * 1.0);
                rating.setRating(lbRating * 2); // Convert 5-star to 10-point
                rating.setOriginalRating(String.format("%.1f/5", lbRating));
                rating.setTotalRatings(2000 + random.nextInt(10000));
                rating.setTotalReviews(200 + random.nextInt(800));
                rating.setSourceUrl("https://letterboxd.com/film/" + rating.getMovie().getTitle().toLowerCase().replace(" ", "-"));
                rating.setSummary("Film enthusiasts appreciate the artistic merit. Strong discussions in film community.");
                rating.setSentiment(lbRating >= 4.0 ? "POSITIVE" : "MIXED");
                break;
        }
    }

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
        
        // Calculate average rating
        Double avgRating = movieRatingRepository.getAverageRatingByMovie(movie);
        summary.put("averageRating", avgRating != null ? Math.round(avgRating * 10.0) / 10.0 : 0.0);
        
        // Overall sentiment analysis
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
        
        // Total social mentions
        long totalMentions = ratings.stream()
            .filter(r -> r.getSocialMentions() != null)
            .mapToLong(MovieRating::getSocialMentions)
            .sum();
        summary.put("totalSocialMentions", totalMentions);
        
        // Check if trending
        boolean isTrending = ratings.stream().anyMatch(r -> Boolean.TRUE.equals(r.getIsTrending()));
        summary.put("isTrending", isTrending);
        
        // Find best rating source
        ratings.stream()
            .filter(r -> r.getRating() != null)
            .max(Comparator.comparing(MovieRating::getRating))
            .ifPresent(best -> {
                summary.put("bestRatingSource", best.getSource());
                summary.put("bestRating", best.getOriginalRating());
            });
        
        return summary;
    }

    @Transactional
    public void refreshRatings(Long movieId) {
        fetchMovieRatings(movieId);
    }
}
