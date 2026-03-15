package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.MovieRating;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TicketSalesRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MovieTalkServiceTest {

    @Autowired
    private MovieTalkService movieTalkService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    private Movie testMovie;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRatingRepository.deleteAll();
        movieRepository.deleteAll();

        testMovie = movieRepository.save(new Movie("Test Movie", "A great movie", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
    }

    @Test
    void testFetchMovieRatings() {
        List<MovieRating> ratings = movieTalkService.fetchMovieRatings(testMovie.getId());

        assertNotNull(ratings);
        assertEquals(6, ratings.size()); // IMDb, Rotten Tomatoes, BookMyShow, Google Users, Twitter, Letterboxd
    }

    @Test
    void testFetchMovieRatingsForNonExistentMovie() {
        List<MovieRating> ratings = movieTalkService.fetchMovieRatings(999L);

        assertNotNull(ratings);
        assertTrue(ratings.isEmpty());
    }

    @Test
    void testFetchMovieRatingsUpdatesExisting() {
        // First fetch
        List<MovieRating> firstFetch = movieTalkService.fetchMovieRatings(testMovie.getId());
        assertEquals(6, firstFetch.size());

        // Second fetch should update existing ratings, not create new ones
        List<MovieRating> secondFetch = movieTalkService.fetchMovieRatings(testMovie.getId());
        assertEquals(6, secondFetch.size());

        // Total count in database should still be 6
        List<MovieRating> allRatings = movieRatingRepository.findByMovie(testMovie);
        assertEquals(6, allRatings.size());
    }

    @Test
    void testGetRatingsForMovie() {
        // Fetch ratings first to populate the database
        movieTalkService.fetchMovieRatings(testMovie.getId());

        List<MovieRating> ratings = movieTalkService.getRatingsForMovie(testMovie.getId());

        assertNotNull(ratings);
        assertEquals(6, ratings.size());
    }

    @Test
    void testGetRatingsForMovieEmpty() {
        List<MovieRating> ratings = movieTalkService.getRatingsForMovie(testMovie.getId());

        assertNotNull(ratings);
        assertTrue(ratings.isEmpty());
    }

    @Test
    void testGetRatingsForNonExistentMovie() {
        List<MovieRating> ratings = movieTalkService.getRatingsForMovie(999L);

        assertNotNull(ratings);
        assertTrue(ratings.isEmpty());
    }

    @Test
    void testGetMovieTalkSummary() {
        // Fetch ratings first
        movieTalkService.fetchMovieRatings(testMovie.getId());

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertNotNull(summary);
        assertEquals(testMovie, summary.get("movie"));
        assertNotNull(summary.get("ratings"));
        assertNotNull(summary.get("averageRating"));
        assertNotNull(summary.get("overallSentiment"));
        assertNotNull(summary.get("sentimentLabel"));
    }

    @Test
    void testGetMovieTalkSummaryForNonExistentMovie() {
        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(999L);

        assertNotNull(summary);
        assertTrue(summary.isEmpty());
    }

    @Test
    void testGetMovieTalkSummaryWithNoRatings() {
        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertNotNull(summary);
        assertEquals(testMovie, summary.get("movie"));
        assertEquals(0.0, summary.get("averageRating"));
    }

    @Test
    void testRefreshRatings() {
        // First fetch
        movieTalkService.fetchMovieRatings(testMovie.getId());
        List<MovieRating> beforeRefresh = movieRatingRepository.findByMovie(testMovie);
        assertEquals(6, beforeRefresh.size());

        // Refresh
        movieTalkService.refreshRatings(testMovie.getId());

        // Should still have 6 ratings
        List<MovieRating> afterRefresh = movieRatingRepository.findByMovie(testMovie);
        assertEquals(6, afterRefresh.size());
    }

    @Test
    void testRatingsHaveRequiredFields() {
        movieTalkService.fetchMovieRatings(testMovie.getId());
        List<MovieRating> ratings = movieTalkService.getRatingsForMovie(testMovie.getId());

        for (MovieRating rating : ratings) {
            assertNotNull(rating.getMovie());
            assertNotNull(rating.getSource());
            assertNotNull(rating.getSentiment());
            assertNotNull(rating.getLastUpdatedAt());
        }
    }

    @Test
    void testIMDbRatingProperties() {
        movieTalkService.fetchMovieRatings(testMovie.getId());
        MovieRating imdb = movieRatingRepository.findByMovieAndSource(testMovie, "IMDb").orElse(null);

        assertNotNull(imdb);
        assertNotNull(imdb.getRating());
        assertNotNull(imdb.getOriginalRating());
        assertNotNull(imdb.getTotalRatings());
        assertNotNull(imdb.getTotalReviews());
        assertNotNull(imdb.getSourceUrl());
        assertNotNull(imdb.getSummary());
        assertTrue(imdb.getRating() >= 7.0 && imdb.getRating() <= 9.5);
    }

    @Test
    void testRottenTomatoesRatingProperties() {
        movieTalkService.fetchMovieRatings(testMovie.getId());
        MovieRating rt = movieRatingRepository.findByMovieAndSource(testMovie, "Rotten Tomatoes").orElse(null);

        assertNotNull(rt);
        assertNotNull(rt.getRating());
        assertNotNull(rt.getOriginalRating());
        assertTrue(rt.getOriginalRating().endsWith("%"));
    }

    @Test
    void testTwitterRatingProperties() {
        movieTalkService.fetchMovieRatings(testMovie.getId());
        MovieRating twitter = movieRatingRepository.findByMovieAndSource(testMovie, "Twitter/X").orElse(null);

        assertNotNull(twitter);
        assertNull(twitter.getRating());
        assertNotNull(twitter.getSocialMentions());
        assertNotNull(twitter.getSocialSentiment());
        assertNotNull(twitter.getPositiveSentimentPct());
        assertNotNull(twitter.getNegativeSentimentPct());
        assertNotNull(twitter.getNeutralSentimentPct());
        assertNotNull(twitter.getTotalEngagement());
        assertEquals("SIMULATED", twitter.getDataSource());
    }

    @Test
    void testSummaryWithPositiveSentiment() {
        // Create ratings with all positive sentiment
        MovieRating rating1 = new MovieRating(testMovie, "IMDb", 9.0);
        rating1.setSentiment("POSITIVE");
        movieRatingRepository.save(rating1);

        MovieRating rating2 = new MovieRating(testMovie, "Rotten Tomatoes", 8.5);
        rating2.setSentiment("POSITIVE");
        movieRatingRepository.save(rating2);

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertEquals("POSITIVE", summary.get("overallSentiment"));
        assertEquals("Excellent Reception", summary.get("sentimentLabel"));
        assertEquals(100L, summary.get("positivePercentage"));
    }

    @Test
    void testSummaryWithMixedSentiment() {
        MovieRating positive = new MovieRating(testMovie, "IMDb", 8.0);
        positive.setSentiment("POSITIVE");
        movieRatingRepository.save(positive);

        MovieRating mixed = new MovieRating(testMovie, "Rotten Tomatoes", 6.0);
        mixed.setSentiment("MIXED");
        movieRatingRepository.save(mixed);

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertEquals("MIXED", summary.get("overallSentiment"));
        assertEquals("Mixed Reception", summary.get("sentimentLabel"));
    }

    @Test
    void testSummaryWithTrending() {
        MovieRating trending = new MovieRating(testMovie, "Twitter/X", null);
        trending.setSentiment("POSITIVE");
        trending.setIsTrending(true);
        trending.setTrendingRank(1);
        movieRatingRepository.save(trending);

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertTrue((Boolean) summary.get("isTrending"));
    }

    @Test
    void testSummaryBestRating() {
        MovieRating high = new MovieRating(testMovie, "IMDb", 9.5);
        high.setSentiment("POSITIVE");
        high.setOriginalRating("9.5/10");
        movieRatingRepository.save(high);

        MovieRating low = new MovieRating(testMovie, "Rotten Tomatoes", 7.0);
        low.setSentiment("POSITIVE");
        low.setOriginalRating("70%");
        movieRatingRepository.save(low);

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertEquals("IMDb", summary.get("bestRatingSource"));
        assertEquals("9.5/10", summary.get("bestRating"));
    }

    @Test
    void testSummarySocialMentions() {
        MovieRating twitter = new MovieRating(testMovie, "Twitter/X", null);
        twitter.setSentiment("POSITIVE");
        twitter.setSocialMentions(50000L);
        movieRatingRepository.save(twitter);

        Map<String, Object> summary = movieTalkService.getMovieTalkSummary(testMovie.getId());

        assertEquals(50000L, summary.get("totalSocialMentions"));
    }
}
