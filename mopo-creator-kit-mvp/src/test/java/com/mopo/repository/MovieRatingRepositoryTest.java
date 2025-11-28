package com.mopo.repository;

import com.mopo.entity.Movie;
import com.mopo.entity.MovieRating;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MovieRatingRepositoryTest {

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private MovieRepository movieRepository;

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

        testMovie = movieRepository.save(new Movie("Test Movie", "Description", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
    }

    @Test
    void testSaveMovieRating() {
        MovieRating rating = new MovieRating(testMovie, "IMDb", 8.5);
        MovieRating savedRating = movieRatingRepository.save(rating);
        
        assertNotNull(savedRating.getId());
        assertEquals(testMovie, savedRating.getMovie());
        assertEquals("IMDb", savedRating.getSource());
        assertEquals(8.5, savedRating.getRating());
    }

    @Test
    void testFindById() {
        MovieRating rating = new MovieRating(testMovie, "IMDb", 8.5);
        MovieRating savedRating = movieRatingRepository.save(rating);

        Optional<MovieRating> found = movieRatingRepository.findById(savedRating.getId());
        
        assertTrue(found.isPresent());
        assertEquals("IMDb", found.get().getSource());
    }

    @Test
    void testFindByMovie() {
        movieRatingRepository.save(new MovieRating(testMovie, "IMDb", 8.5));
        movieRatingRepository.save(new MovieRating(testMovie, "Rotten Tomatoes", 9.0));

        List<MovieRating> ratings = movieRatingRepository.findByMovie(testMovie);
        
        assertEquals(2, ratings.size());
    }

    @Test
    void testFindByMovieOrderByRatingDesc() {
        movieRatingRepository.save(new MovieRating(testMovie, "IMDb", 7.5));
        movieRatingRepository.save(new MovieRating(testMovie, "Rotten Tomatoes", 9.0));
        movieRatingRepository.save(new MovieRating(testMovie, "BookMyShow", 8.2));

        List<MovieRating> ratings = movieRatingRepository.findByMovieOrderByRatingDesc(testMovie);
        
        assertEquals(3, ratings.size());
        assertEquals("Rotten Tomatoes", ratings.get(0).getSource());
        assertEquals("BookMyShow", ratings.get(1).getSource());
        assertEquals("IMDb", ratings.get(2).getSource());
    }

    @Test
    void testFindByMovieAndSource() {
        movieRatingRepository.save(new MovieRating(testMovie, "IMDb", 8.5));
        movieRatingRepository.save(new MovieRating(testMovie, "Rotten Tomatoes", 9.0));

        Optional<MovieRating> imdbRating = movieRatingRepository.findByMovieAndSource(testMovie, "IMDb");
        Optional<MovieRating> rtRating = movieRatingRepository.findByMovieAndSource(testMovie, "Rotten Tomatoes");
        Optional<MovieRating> notFound = movieRatingRepository.findByMovieAndSource(testMovie, "NonExistent");

        assertTrue(imdbRating.isPresent());
        assertEquals(8.5, imdbRating.get().getRating());
        assertTrue(rtRating.isPresent());
        assertEquals(9.0, rtRating.get().getRating());
        assertFalse(notFound.isPresent());
    }

    @Test
    void testGetAverageRatingByMovie() {
        movieRatingRepository.save(new MovieRating(testMovie, "IMDb", 8.0));
        movieRatingRepository.save(new MovieRating(testMovie, "Rotten Tomatoes", 9.0));
        movieRatingRepository.save(new MovieRating(testMovie, "BookMyShow", 7.0));

        Double avgRating = movieRatingRepository.getAverageRatingByMovie(testMovie);
        
        assertNotNull(avgRating);
        assertEquals(8.0, avgRating, 0.01);
    }

    @Test
    void testGetAverageRatingByMovieWithNoRatings() {
        Movie emptyMovie = movieRepository.save(new Movie("Empty Movie", "Description", "/img/empty.jpg", LocalDate.now()));

        Double avgRating = movieRatingRepository.getAverageRatingByMovie(emptyMovie);
        
        assertNull(avgRating);
    }

    @Test
    void testFindTopRatingsByMovie() {
        movieRatingRepository.save(new MovieRating(testMovie, "IMDb", 8.5));
        movieRatingRepository.save(new MovieRating(testMovie, "Rotten Tomatoes", 9.2));
        
        MovieRating nullRating = new MovieRating();
        nullRating.setMovie(testMovie);
        nullRating.setSource("Twitter");
        nullRating.setRating(null); // Twitter doesn't have traditional ratings
        movieRatingRepository.save(nullRating);

        List<MovieRating> topRatings = movieRatingRepository.findTopRatingsByMovie(testMovie);
        
        assertEquals(2, topRatings.size());
        assertEquals("Rotten Tomatoes", topRatings.get(0).getSource());
    }

    @Test
    void testFindByIsTrendingTrue() {
        MovieRating trending1 = new MovieRating(testMovie, "IMDb", 8.5);
        trending1.setIsTrending(true);
        movieRatingRepository.save(trending1);

        MovieRating trending2 = new MovieRating(testMovie, "Twitter", null);
        trending2.setIsTrending(true);
        movieRatingRepository.save(trending2);

        MovieRating notTrending = new MovieRating(testMovie, "Rotten Tomatoes", 9.0);
        notTrending.setIsTrending(false);
        movieRatingRepository.save(notTrending);

        List<MovieRating> trendingRatings = movieRatingRepository.findByIsTrendingTrue();

        assertEquals(2, trendingRatings.size());
    }

    @Test
    void testFindLatestRatingsByMovie() {
        MovieRating older = new MovieRating(testMovie, "IMDb", 8.5);
        older.setLastUpdatedAt(LocalDateTime.now().minusDays(2));
        movieRatingRepository.save(older);

        MovieRating newer = new MovieRating(testMovie, "Rotten Tomatoes", 9.0);
        newer.setLastUpdatedAt(LocalDateTime.now());
        movieRatingRepository.save(newer);

        List<MovieRating> latestRatings = movieRatingRepository.findLatestRatingsByMovie(testMovie);
        
        assertEquals(2, latestRatings.size());
        assertEquals("Rotten Tomatoes", latestRatings.get(0).getSource());
    }

    @Test
    void testDeleteMovieRating() {
        MovieRating rating = new MovieRating(testMovie, "IMDb", 8.5);
        MovieRating savedRating = movieRatingRepository.save(rating);
        Long ratingId = savedRating.getId();

        movieRatingRepository.deleteById(ratingId);

        assertFalse(movieRatingRepository.findById(ratingId).isPresent());
    }

    @Test
    void testUpdateMovieRating() {
        MovieRating rating = new MovieRating(testMovie, "IMDb", 8.5);
        MovieRating savedRating = movieRatingRepository.save(rating);

        savedRating.setRating(9.0);
        savedRating.setSentiment("POSITIVE");
        savedRating.setTotalRatings(100000);
        MovieRating updatedRating = movieRatingRepository.save(savedRating);

        assertEquals(9.0, updatedRating.getRating());
        assertEquals("POSITIVE", updatedRating.getSentiment());
        assertEquals(100000, updatedRating.getTotalRatings());
        assertEquals(savedRating.getId(), updatedRating.getId());
    }

    @Test
    void testSaveRatingWithAllFields() {
        MovieRating rating = new MovieRating();
        rating.setMovie(testMovie);
        rating.setSource("IMDb");
        rating.setSourceUrl("https://www.imdb.com/title/tt1234567");
        rating.setRating(8.7);
        rating.setOriginalRating("8.7/10");
        rating.setTotalReviews(5000);
        rating.setTotalRatings(150000);
        rating.setSummary("Excellent movie with great performances");
        rating.setSentiment("POSITIVE");
        rating.setIsTrending(true);
        rating.setTrendingRank(3);
        rating.setSocialMentions(50000L);
        rating.setSocialSentiment("85% Positive");

        MovieRating savedRating = movieRatingRepository.save(rating);

        assertNotNull(savedRating.getId());
        assertEquals("https://www.imdb.com/title/tt1234567", savedRating.getSourceUrl());
        assertEquals("8.7/10", savedRating.getOriginalRating());
        assertEquals(5000, savedRating.getTotalReviews());
        assertEquals(150000, savedRating.getTotalRatings());
        assertEquals("Excellent movie with great performances", savedRating.getSummary());
        assertEquals("POSITIVE", savedRating.getSentiment());
        assertTrue(savedRating.getIsTrending());
        assertEquals(3, savedRating.getTrendingRank());
        assertEquals(50000L, savedRating.getSocialMentions());
        assertEquals("85% Positive", savedRating.getSocialSentiment());
    }
}
