package com.mopo.repository;

import com.mopo.entity.Movie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class MovieRepositoryTest {

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        movieRatingRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRepository.deleteAll();
    }

    @Test
    void testSaveMovie() {
        Movie movie = new Movie("Test Movie", "A great movie", "/img/poster.jpg", LocalDate.of(2024, 6, 15));
        Movie savedMovie = movieRepository.save(movie);
        
        assertNotNull(savedMovie.getId());
        assertEquals("Test Movie", savedMovie.getTitle());
    }

    @Test
    void testFindById() {
        Movie movie = new Movie("Test Movie", "Description", "/img/poster.jpg", LocalDate.of(2024, 6, 15));
        Movie savedMovie = movieRepository.save(movie);

        Optional<Movie> found = movieRepository.findById(savedMovie.getId());
        
        assertTrue(found.isPresent());
        assertEquals("Test Movie", found.get().getTitle());
    }

    @Test
    void testFindByIdNotFound() {
        Optional<Movie> found = movieRepository.findById(999L);
        assertFalse(found.isPresent());
    }

    @Test
    void testFindByTitle() {
        Movie movie = new Movie("Unique Title", "Description", "/img/poster.jpg", LocalDate.of(2024, 6, 15));
        movieRepository.save(movie);

        Optional<Movie> found = movieRepository.findByTitle("Unique Title");
        
        assertTrue(found.isPresent());
        assertEquals("Unique Title", found.get().getTitle());
    }

    @Test
    void testFindByTitleNotFound() {
        Optional<Movie> found = movieRepository.findByTitle("Non-existent Movie");
        assertFalse(found.isPresent());
    }

    @Test
    void testFindByTitleContainingIgnoreCase() {
        movieRepository.save(new Movie("Action Movie", "Description", "/img/action.jpg", LocalDate.of(2024, 1, 1)));
        movieRepository.save(new Movie("The Action Hero", "Description", "/img/hero.jpg", LocalDate.of(2024, 2, 1)));
        movieRepository.save(new Movie("Drama Film", "Description", "/img/drama.jpg", LocalDate.of(2024, 3, 1)));

        List<Movie> found = movieRepository.findByTitleContainingIgnoreCase("action");
        
        assertEquals(2, found.size());
    }

    @Test
    void testFindByLanguage() {
        Movie english = new Movie("English Movie", "Description", "/img/en.jpg", LocalDate.of(2024, 1, 1));
        english.setLanguage("English");
        movieRepository.save(english);

        Movie hindi = new Movie("Hindi Movie", "Description", "/img/hi.jpg", LocalDate.of(2024, 2, 1));
        hindi.setLanguage("Hindi");
        movieRepository.save(hindi);

        List<Movie> englishMovies = movieRepository.findByLanguage("English");
        List<Movie> hindiMovies = movieRepository.findByLanguage("Hindi");

        assertEquals(1, englishMovies.size());
        assertEquals(1, hindiMovies.size());
    }

    @Test
    void testFindByGenreContainingIgnoreCase() {
        Movie action = new Movie("Action Movie", "Description", "/img/action.jpg", LocalDate.of(2024, 1, 1));
        action.setGenre("Action, Thriller");
        movieRepository.save(action);

        Movie drama = new Movie("Drama Movie", "Description", "/img/drama.jpg", LocalDate.of(2024, 2, 1));
        drama.setGenre("Drama, Romance");
        movieRepository.save(drama);

        List<Movie> actionMovies = movieRepository.findByGenreContainingIgnoreCase("action");
        List<Movie> dramaMovies = movieRepository.findByGenreContainingIgnoreCase("drama");

        assertEquals(1, actionMovies.size());
        assertEquals(1, dramaMovies.size());
    }

    @Test
    void testFindAllOrderByReleaseDateDesc() {
        movieRepository.save(new Movie("Old Movie", "Description", "/img/old.jpg", LocalDate.of(2023, 1, 1)));
        movieRepository.save(new Movie("Recent Movie", "Description", "/img/recent.jpg", LocalDate.of(2024, 6, 1)));
        movieRepository.save(new Movie("New Movie", "Description", "/img/new.jpg", LocalDate.of(2024, 12, 1)));

        List<Movie> movies = movieRepository.findAllOrderByReleaseDateDesc();

        assertEquals(3, movies.size());
        assertEquals("New Movie", movies.get(0).getTitle());
        assertEquals("Recent Movie", movies.get(1).getTitle());
        assertEquals("Old Movie", movies.get(2).getTitle());
    }

    @Test
    void testFindReleasedMovies() {
        movieRepository.save(new Movie("Released Movie", "Description", "/img/released.jpg", LocalDate.now().minusDays(30)));
        movieRepository.save(new Movie("Today Release", "Description", "/img/today.jpg", LocalDate.now()));
        movieRepository.save(new Movie("Future Movie", "Description", "/img/future.jpg", LocalDate.now().plusDays(30)));

        List<Movie> releasedMovies = movieRepository.findReleasedMovies();

        assertEquals(2, releasedMovies.size());
    }

    @Test
    void testDeleteMovie() {
        Movie movie = new Movie("Test Movie", "Description", "/img/test.jpg", LocalDate.of(2024, 6, 15));
        Movie savedMovie = movieRepository.save(movie);
        Long movieId = savedMovie.getId();

        movieRepository.deleteById(movieId);

        assertFalse(movieRepository.findById(movieId).isPresent());
    }

    @Test
    void testUpdateMovie() {
        Movie movie = new Movie("Original Title", "Original Description", "/img/original.jpg", LocalDate.of(2024, 1, 1));
        Movie savedMovie = movieRepository.save(movie);

        savedMovie.setTitle("Updated Title");
        savedMovie.setDescription("Updated Description");
        savedMovie.setGenre("Action");
        Movie updatedMovie = movieRepository.save(savedMovie);

        assertEquals("Updated Title", updatedMovie.getTitle());
        assertEquals("Updated Description", updatedMovie.getDescription());
        assertEquals("Action", updatedMovie.getGenre());
        assertEquals(savedMovie.getId(), updatedMovie.getId());
    }

    @Test
    void testFindAll() {
        movieRepository.save(new Movie("Movie 1", "Description 1", "/img/movie1.jpg", LocalDate.of(2024, 1, 1)));
        movieRepository.save(new Movie("Movie 2", "Description 2", "/img/movie2.jpg", LocalDate.of(2024, 2, 1)));
        movieRepository.save(new Movie("Movie 3", "Description 3", "/img/movie3.jpg", LocalDate.of(2024, 3, 1)));

        List<Movie> allMovies = movieRepository.findAll();
        assertEquals(3, allMovies.size());
    }
}
