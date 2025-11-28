package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.junit.jupiter.api.Assertions.*;

class MovieTest {

    @Test
    void testDefaultConstructor() {
        Movie movie = new Movie();
        assertNull(movie.getId());
        assertNull(movie.getTitle());
        assertNull(movie.getDescription());
        assertNull(movie.getPosterUrl());
        assertNull(movie.getReleaseDate());
    }

    @Test
    void testParameterizedConstructor() {
        LocalDate releaseDate = LocalDate.of(2024, 6, 15);
        Movie movie = new Movie("Test Movie", "A great movie", "/img/poster.jpg", releaseDate);
        
        assertEquals("Test Movie", movie.getTitle());
        assertEquals("A great movie", movie.getDescription());
        assertEquals("/img/poster.jpg", movie.getPosterUrl());
        assertEquals(releaseDate, movie.getReleaseDate());
    }

    @Test
    void testSettersAndGetters() {
        Movie movie = new Movie();
        LocalDate releaseDate = LocalDate.of(2024, 12, 25);
        
        movie.setId(1L);
        movie.setTitle("Action Movie");
        movie.setDescription("An action-packed adventure");
        movie.setPosterUrl("/img/action.jpg");
        movie.setTrailerUrl("https://youtube.com/trailer");
        movie.setGenre("Action");
        movie.setLanguage("English");
        movie.setDirector("Steven Spielberg");
        movie.setProducer("Warner Bros");
        movie.setCast("Tom Cruise, Scarlett Johansson");
        movie.setReleaseDate(releaseDate);
        movie.setRuntimeMinutes(150);
        movie.setCertification("UA");
        movie.setBudget(new BigDecimal("100000000"));
        movie.setBannerUrl("/img/banner.jpg");
        
        assertEquals(1L, movie.getId());
        assertEquals("Action Movie", movie.getTitle());
        assertEquals("An action-packed adventure", movie.getDescription());
        assertEquals("/img/action.jpg", movie.getPosterUrl());
        assertEquals("https://youtube.com/trailer", movie.getTrailerUrl());
        assertEquals("Action", movie.getGenre());
        assertEquals("English", movie.getLanguage());
        assertEquals("Steven Spielberg", movie.getDirector());
        assertEquals("Warner Bros", movie.getProducer());
        assertEquals("Tom Cruise, Scarlett Johansson", movie.getCast());
        assertEquals(releaseDate, movie.getReleaseDate());
        assertEquals(150, movie.getRuntimeMinutes());
        assertEquals("UA", movie.getCertification());
        assertEquals(new BigDecimal("100000000"), movie.getBudget());
        assertEquals("/img/banner.jpg", movie.getBannerUrl());
    }

    @Test
    void testMovieWithNullOptionalFields() {
        LocalDate releaseDate = LocalDate.now();
        Movie movie = new Movie("Movie Title", "Description", null, releaseDate);
        
        assertNull(movie.getPosterUrl());
        assertNull(movie.getTrailerUrl());
        assertNull(movie.getGenre());
        assertNull(movie.getLanguage());
        assertNull(movie.getDirector());
        assertNull(movie.getProducer());
        assertNull(movie.getCast());
        assertNull(movie.getRuntimeMinutes());
        assertNull(movie.getCertification());
        assertNull(movie.getBudget());
        assertNull(movie.getBannerUrl());
    }

    @Test
    void testUpdateMovieFields() {
        Movie movie = new Movie("Original Title", "Original Description", "/img/original.jpg", LocalDate.of(2024, 1, 1));
        
        movie.setTitle("Updated Title");
        movie.setDescription("Updated Description");
        movie.setPosterUrl("/img/updated.jpg");
        movie.setReleaseDate(LocalDate.of(2024, 6, 1));
        
        assertEquals("Updated Title", movie.getTitle());
        assertEquals("Updated Description", movie.getDescription());
        assertEquals("/img/updated.jpg", movie.getPosterUrl());
        assertEquals(LocalDate.of(2024, 6, 1), movie.getReleaseDate());
    }
}
