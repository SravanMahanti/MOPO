package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class MovieRatingTest {

    @Test
    void testDefaultConstructor() {
        MovieRating rating = new MovieRating();
        
        assertNull(rating.getId());
        assertNull(rating.getMovie());
        assertNull(rating.getSource());
        assertNull(rating.getSourceUrl());
        assertNull(rating.getRating());
        assertNull(rating.getOriginalRating());
        assertNull(rating.getTotalReviews());
        assertNull(rating.getTotalRatings());
        assertNull(rating.getSummary());
        assertNull(rating.getSentiment());
        assertNull(rating.getIsTrending());
        assertNull(rating.getTrendingRank());
        assertNull(rating.getSocialMentions());
        assertNull(rating.getSocialSentiment());
        assertNotNull(rating.getFetchedAt());
        assertNotNull(rating.getLastUpdatedAt());
    }

    @Test
    void testParameterizedConstructor() {
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        MovieRating rating = new MovieRating(movie, "IMDb", 8.5);
        
        assertEquals(movie, rating.getMovie());
        assertEquals("IMDb", rating.getSource());
        assertEquals(8.5, rating.getRating());
        assertNotNull(rating.getFetchedAt());
        assertNotNull(rating.getLastUpdatedAt());
    }

    @Test
    void testSettersAndGetters() {
        MovieRating rating = new MovieRating();
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        LocalDateTime fetchedAt = LocalDateTime.of(2024, 6, 15, 10, 30);
        LocalDateTime lastUpdatedAt = LocalDateTime.of(2024, 6, 16, 12, 0);
        
        rating.setId(1L);
        rating.setMovie(movie);
        rating.setSource("Rotten Tomatoes");
        rating.setSourceUrl("https://rottentomatoes.com/movie");
        rating.setRating(9.2);
        rating.setOriginalRating("92%");
        rating.setTotalReviews(150);
        rating.setTotalRatings(10000);
        rating.setSummary("Critics love this movie");
        rating.setSentiment("POSITIVE");
        rating.setIsTrending(true);
        rating.setTrendingRank(3);
        rating.setSocialMentions(50000L);
        rating.setSocialSentiment("85% Positive");
        rating.setFetchedAt(fetchedAt);
        rating.setLastUpdatedAt(lastUpdatedAt);
        
        assertEquals(1L, rating.getId());
        assertEquals(movie, rating.getMovie());
        assertEquals("Rotten Tomatoes", rating.getSource());
        assertEquals("https://rottentomatoes.com/movie", rating.getSourceUrl());
        assertEquals(9.2, rating.getRating());
        assertEquals("92%", rating.getOriginalRating());
        assertEquals(150, rating.getTotalReviews());
        assertEquals(10000, rating.getTotalRatings());
        assertEquals("Critics love this movie", rating.getSummary());
        assertEquals("POSITIVE", rating.getSentiment());
        assertTrue(rating.getIsTrending());
        assertEquals(3, rating.getTrendingRank());
        assertEquals(50000L, rating.getSocialMentions());
        assertEquals("85% Positive", rating.getSocialSentiment());
        assertEquals(fetchedAt, rating.getFetchedAt());
        assertEquals(lastUpdatedAt, rating.getLastUpdatedAt());
    }

    @Test
    void testTimestampsAreSetOnCreation() {
        LocalDateTime before = LocalDateTime.now();
        MovieRating rating = new MovieRating();
        LocalDateTime after = LocalDateTime.now();
        
        assertNotNull(rating.getFetchedAt());
        assertNotNull(rating.getLastUpdatedAt());
        assertTrue(!rating.getFetchedAt().isBefore(before));
        assertTrue(!rating.getFetchedAt().isAfter(after));
        assertTrue(!rating.getLastUpdatedAt().isBefore(before));
        assertTrue(!rating.getLastUpdatedAt().isAfter(after));
    }

    @Test
    void testSentimentValues() {
        MovieRating rating = new MovieRating();
        
        rating.setSentiment("POSITIVE");
        assertEquals("POSITIVE", rating.getSentiment());
        
        rating.setSentiment("MIXED");
        assertEquals("MIXED", rating.getSentiment());
        
        rating.setSentiment("NEGATIVE");
        assertEquals("NEGATIVE", rating.getSentiment());
    }

    @Test
    void testRatingSources() {
        MovieRating rating = new MovieRating();
        
        String[] sources = {"IMDb", "Rotten Tomatoes", "BookMyShow", "Google Users", "Twitter", "Letterboxd"};
        for (String source : sources) {
            rating.setSource(source);
            assertEquals(source, rating.getSource());
        }
    }

    @Test
    void testRatingWithNullValue() {
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        MovieRating rating = new MovieRating(movie, "Twitter", null);
        
        assertEquals(movie, rating.getMovie());
        assertEquals("Twitter", rating.getSource());
        assertNull(rating.getRating());
    }

    @Test
    void testTrendingRank() {
        MovieRating rating = new MovieRating();
        
        rating.setIsTrending(true);
        rating.setTrendingRank(1);
        
        assertTrue(rating.getIsTrending());
        assertEquals(1, rating.getTrendingRank());
        
        rating.setIsTrending(false);
        rating.setTrendingRank(null);
        
        assertFalse(rating.getIsTrending());
        assertNull(rating.getTrendingRank());
    }
}
