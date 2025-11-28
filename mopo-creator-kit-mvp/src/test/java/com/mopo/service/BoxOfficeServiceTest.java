package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.Theatre;
import com.mopo.entity.TicketSales;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TheatreRepository;
import com.mopo.repository.TicketSalesRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class BoxOfficeServiceTest {

    @Autowired
    private BoxOfficeService boxOfficeService;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TheatreRepository theatreRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    private Movie testMovie;
    private Theatre testTheatre;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        movieRatingRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRepository.deleteAll();
        theatreRepository.deleteAll();

        testMovie = movieRepository.save(new Movie("Test Movie", "A great movie", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
        testTheatre = theatreRepository.save(new Theatre("Test Theatre", "Mumbai", 5, 500));
    }

    @Test
    void testGetAllMovies() {
        movieRepository.save(new Movie("Movie 1", "Description 1", "/img/m1.jpg", LocalDate.of(2024, 7, 1)));
        movieRepository.save(new Movie("Movie 2", "Description 2", "/img/m2.jpg", LocalDate.of(2024, 6, 1)));

        List<Movie> movies = boxOfficeService.getAllMovies();

        assertNotNull(movies);
        assertEquals(3, movies.size());
        // Should be ordered by release date desc
        assertEquals("Movie 1", movies.get(0).getTitle());
    }

    @Test
    void testGetMovieById() {
        Optional<Movie> found = boxOfficeService.getMovieById(testMovie.getId());

        assertTrue(found.isPresent());
        assertEquals("Test Movie", found.get().getTitle());
    }

    @Test
    void testGetMovieByIdNotFound() {
        Optional<Movie> found = boxOfficeService.getMovieById(999L);

        assertFalse(found.isPresent());
    }

    @Test
    void testSaveMovie() {
        Movie newMovie = new Movie("New Movie", "New Description", "/img/new.jpg", LocalDate.now());
        Movie savedMovie = boxOfficeService.saveMovie(newMovie);

        assertNotNull(savedMovie.getId());
        assertEquals("New Movie", savedMovie.getTitle());
    }

    @Test
    void testGetAllTheatres() {
        theatreRepository.save(new Theatre("Theatre 1", "Delhi", 4, 400));
        Theatre inactive = new Theatre("Inactive Theatre", "Chennai", 2, 200);
        inactive.setIsActive(false);
        theatreRepository.save(inactive);

        List<Theatre> theatres = boxOfficeService.getAllTheatres();

        // Should only return active theatres
        assertEquals(2, theatres.size());
    }

    @Test
    void testSaveTheatre() {
        Theatre newTheatre = new Theatre("New Theatre", "Bangalore", 6, 600);
        Theatre savedTheatre = boxOfficeService.saveTheatre(newTheatre);

        assertNotNull(savedTheatre.getId());
        assertEquals("New Theatre", savedTheatre.getName());
    }

    @Test
    void testRecordSales() {
        TicketSales sales = new TicketSales();
        sales.setMovie(testMovie);
        sales.setTheatre(testTheatre);
        sales.setSalesDate(LocalDate.now());
        sales.setRegularTickets(100);
        sales.setPremiumTickets(50);
        sales.setVipTickets(20);
        sales.setChildTickets(30);
        sales.setSeniorTickets(10);
        sales.setRegularRevenue(new BigDecimal("20000"));
        sales.setPremiumRevenue(new BigDecimal("15000"));
        sales.setVipRevenue(new BigDecimal("10000"));
        sales.setChildRevenue(new BigDecimal("4500"));
        sales.setSeniorRevenue(new BigDecimal("1500"));

        TicketSales savedSales = boxOfficeService.recordSales(sales);

        assertNotNull(savedSales.getId());
        assertEquals(210, savedSales.getTotalTickets()); // 100+50+20+30+10
        assertEquals(0, new BigDecimal("51000").compareTo(savedSales.getGrossRevenue())); // 20000+15000+10000+4500+1500
        assertEquals(0, new BigDecimal("25500").compareTo(savedSales.getNetRevenue())); // 50% of gross
    }

    @Test
    void testRecordSalesWithNullValues() {
        TicketSales sales = new TicketSales();
        sales.setMovie(testMovie);
        sales.setTheatre(testTheatre);
        sales.setSalesDate(LocalDate.now());
        sales.setRegularTickets(100);
        sales.setRegularRevenue(new BigDecimal("20000"));
        // Other fields are null/default

        TicketSales savedSales = boxOfficeService.recordSales(sales);

        assertNotNull(savedSales.getId());
        assertEquals(100, savedSales.getTotalTickets());
        assertEquals(0, new BigDecimal("20000").compareTo(savedSales.getGrossRevenue()));
    }

    @Test
    void testGetBoxOfficeAnalyticsWithNoSales() {
        Map<String, Object> analytics = boxOfficeService.getBoxOfficeAnalytics(testMovie.getId());

        assertNotNull(analytics);
        assertEquals(testMovie, analytics.get("movie"));
        assertEquals(0L, analytics.get("totalTickets"));
        assertEquals(BigDecimal.ZERO, analytics.get("totalGrossRevenue"));
    }

    @Test
    void testGetBoxOfficeAnalyticsWithSales() {
        // Add some sales
        TicketSales sales1 = new TicketSales();
        sales1.setMovie(testMovie);
        sales1.setTheatre(testTheatre);
        sales1.setSalesDate(LocalDate.now().minusDays(1));
        sales1.setTotalTickets(100);
        sales1.setGrossRevenue(new BigDecimal("20000"));
        sales1.setNetRevenue(new BigDecimal("10000"));
        sales1.setOccupancyPercentage(80.0);
        ticketSalesRepository.save(sales1);

        TicketSales sales2 = new TicketSales();
        sales2.setMovie(testMovie);
        sales2.setTheatre(testTheatre);
        sales2.setSalesDate(LocalDate.now());
        sales2.setTotalTickets(150);
        sales2.setGrossRevenue(new BigDecimal("30000"));
        sales2.setNetRevenue(new BigDecimal("15000"));
        sales2.setOccupancyPercentage(60.0);
        ticketSalesRepository.save(sales2);

        Map<String, Object> analytics = boxOfficeService.getBoxOfficeAnalytics(testMovie.getId());

        assertNotNull(analytics);
        assertEquals(testMovie, analytics.get("movie"));
        assertEquals(250L, analytics.get("totalTickets"));
        assertEquals(0, new BigDecimal("50000").compareTo((BigDecimal) analytics.get("totalGrossRevenue")));
        assertEquals(0, new BigDecimal("25000").compareTo((BigDecimal) analytics.get("totalNetRevenue")));
        assertEquals(70.0, (Double) analytics.get("averageOccupancy"), 0.01);
        assertEquals(1L, analytics.get("theatreCount"));
    }

    @Test
    void testGetBoxOfficeAnalyticsForNonExistentMovie() {
        Map<String, Object> analytics = boxOfficeService.getBoxOfficeAnalytics(999L);

        assertNotNull(analytics);
        assertTrue(analytics.isEmpty());
    }

    @Test
    void testGetSalesHistory() {
        TicketSales sales1 = new TicketSales();
        sales1.setMovie(testMovie);
        sales1.setTheatre(testTheatre);
        sales1.setSalesDate(LocalDate.of(2024, 6, 1));
        ticketSalesRepository.save(sales1);

        TicketSales sales2 = new TicketSales();
        sales2.setMovie(testMovie);
        sales2.setTheatre(testTheatre);
        sales2.setSalesDate(LocalDate.of(2024, 6, 5));
        ticketSalesRepository.save(sales2);

        List<TicketSales> history = boxOfficeService.getSalesHistory(testMovie.getId());

        assertEquals(2, history.size());
        // Should be ordered by sales date desc
        assertEquals(LocalDate.of(2024, 6, 5), history.get(0).getSalesDate());
    }

    @Test
    void testGetSalesHistoryForNonExistentMovie() {
        List<TicketSales> history = boxOfficeService.getSalesHistory(999L);

        assertNotNull(history);
        assertTrue(history.isEmpty());
    }

    @Test
    void testFormatIndianCurrencyNull() {
        String formatted = boxOfficeService.formatIndianCurrency(null);
        assertEquals("₹0", formatted);
    }

    @Test
    void testFormatIndianCurrencyCrores() {
        String formatted = boxOfficeService.formatIndianCurrency(new BigDecimal("150000000"));
        assertEquals("₹15.00 Cr", formatted);
    }

    @Test
    void testFormatIndianCurrencyLakhs() {
        String formatted = boxOfficeService.formatIndianCurrency(new BigDecimal("5000000"));
        assertEquals("₹50.00 L", formatted);
    }

    @Test
    void testFormatIndianCurrencyThousands() {
        String formatted = boxOfficeService.formatIndianCurrency(new BigDecimal("50000"));
        assertEquals("₹50.00 K", formatted);
    }

    @Test
    void testFormatIndianCurrencySmallAmount() {
        String formatted = boxOfficeService.formatIndianCurrency(new BigDecimal("500"));
        assertEquals("₹500", formatted);
    }

    @Test
    void testGetBoxOfficeAnalyticsWithDaysSinceRelease() {
        // Set release date to 10 days ago
        testMovie.setReleaseDate(LocalDate.now().minusDays(10));
        movieRepository.save(testMovie);

        TicketSales sales = new TicketSales();
        sales.setMovie(testMovie);
        sales.setTheatre(testTheatre);
        sales.setSalesDate(LocalDate.now());
        sales.setTotalTickets(100);
        sales.setGrossRevenue(new BigDecimal("100000"));
        ticketSalesRepository.save(sales);

        Map<String, Object> analytics = boxOfficeService.getBoxOfficeAnalytics(testMovie.getId());

        assertNotNull(analytics);
        assertEquals(10L, analytics.get("daysSinceRelease"));
        assertNotNull(analytics.get("averagePerDay"));
    }
}
