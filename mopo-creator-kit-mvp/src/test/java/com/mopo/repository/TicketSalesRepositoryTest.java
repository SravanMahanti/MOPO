package com.mopo.repository;

import com.mopo.entity.Movie;
import com.mopo.entity.Theatre;
import com.mopo.entity.TicketSales;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class TicketSalesRepositoryTest {

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TheatreRepository theatreRepository;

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

        testMovie = movieRepository.save(new Movie("Test Movie", "Description", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
        testTheatre = theatreRepository.save(new Theatre("Test Theatre", "Mumbai", 5, 500));
    }

    @Test
    void testSaveTicketSales() {
        TicketSales sales = createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000"));
        TicketSales savedSales = ticketSalesRepository.save(sales);
        
        assertNotNull(savedSales.getId());
        assertEquals(testMovie, savedSales.getMovie());
        assertEquals(testTheatre, savedSales.getTheatre());
    }

    @Test
    void testFindByMovie() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 150, new BigDecimal("30000")));

        List<TicketSales> sales = ticketSalesRepository.findByMovie(testMovie);
        
        assertEquals(2, sales.size());
    }

    @Test
    void testFindByTheatre() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000")));

        List<TicketSales> sales = ticketSalesRepository.findByTheatre(testTheatre);
        
        assertEquals(1, sales.size());
    }

    @Test
    void testFindByMovieAndSalesDateBetween() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 1), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 5), 150, new BigDecimal("30000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 10), 200, new BigDecimal("40000")));

        List<TicketSales> sales = ticketSalesRepository.findByMovieAndSalesDateBetween(
            testMovie, LocalDate.of(2024, 6, 1), LocalDate.of(2024, 6, 7)
        );
        
        assertEquals(2, sales.size());
    }

    @Test
    void testFindByMovieOrderBySalesDateAsc() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 5), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 1), 150, new BigDecimal("30000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 10), 200, new BigDecimal("40000")));

        List<TicketSales> sales = ticketSalesRepository.findByMovieOrderBySalesDateAsc(testMovie);
        
        assertEquals(3, sales.size());
        assertEquals(LocalDate.of(2024, 6, 1), sales.get(0).getSalesDate());
        assertEquals(LocalDate.of(2024, 6, 5), sales.get(1).getSalesDate());
        assertEquals(LocalDate.of(2024, 6, 10), sales.get(2).getSalesDate());
    }

    @Test
    void testFindByMovieOrderBySalesDateDesc() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 5), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 1), 150, new BigDecimal("30000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 10), 200, new BigDecimal("40000")));

        List<TicketSales> sales = ticketSalesRepository.findByMovieOrderBySalesDateDesc(testMovie);
        
        assertEquals(3, sales.size());
        assertEquals(LocalDate.of(2024, 6, 10), sales.get(0).getSalesDate());
        assertEquals(LocalDate.of(2024, 6, 5), sales.get(1).getSalesDate());
        assertEquals(LocalDate.of(2024, 6, 1), sales.get(2).getSalesDate());
    }

    @Test
    void testGetTotalTicketsByMovie() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 150, new BigDecimal("30000")));

        Long totalTickets = ticketSalesRepository.getTotalTicketsByMovie(testMovie);
        
        assertEquals(250L, totalTickets);
    }

    @Test
    void testGetTotalGrossRevenueByMovie() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 150, new BigDecimal("30000")));

        BigDecimal totalGross = ticketSalesRepository.getTotalGrossRevenueByMovie(testMovie);
        
        assertEquals(0, new BigDecimal("50000").compareTo(totalGross));
    }

    @Test
    void testGetTotalNetRevenueByMovie() {
        TicketSales sales1 = createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000"));
        sales1.setNetRevenue(new BigDecimal("10000"));
        ticketSalesRepository.save(sales1);

        TicketSales sales2 = createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 150, new BigDecimal("30000"));
        sales2.setNetRevenue(new BigDecimal("15000"));
        ticketSalesRepository.save(sales2);

        BigDecimal totalNet = ticketSalesRepository.getTotalNetRevenueByMovie(testMovie);
        
        assertEquals(0, new BigDecimal("25000").compareTo(totalNet));
    }

    @Test
    void testGetAverageOccupancyByMovie() {
        TicketSales sales1 = createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000"));
        sales1.setOccupancyPercentage(80.0);
        ticketSalesRepository.save(sales1);

        TicketSales sales2 = createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 150, new BigDecimal("30000"));
        sales2.setOccupancyPercentage(60.0);
        ticketSalesRepository.save(sales2);

        Double avgOccupancy = ticketSalesRepository.getAverageOccupancyByMovie(testMovie);
        
        assertNotNull(avgOccupancy);
        assertEquals(70.0, avgOccupancy, 0.01);
    }

    @Test
    void testGetUniqueTheatreCountByMovie() {
        Theatre theatre2 = theatreRepository.save(new Theatre("Theatre 2", "Delhi", 4, 400));

        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now(), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, theatre2, LocalDate.now(), 150, new BigDecimal("30000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.now().minusDays(1), 200, new BigDecimal("40000")));

        Long theatreCount = ticketSalesRepository.getUniqueTheatreCountByMovie(testMovie);
        
        assertEquals(2L, theatreCount);
    }

    @Test
    void testGetDailySalesSummaryByMovie() {
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 1), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 1), 50, new BigDecimal("10000")));
        ticketSalesRepository.save(createTicketSales(testMovie, testTheatre, LocalDate.of(2024, 6, 2), 150, new BigDecimal("30000")));

        List<Object[]> dailySales = ticketSalesRepository.getDailySalesSummaryByMovie(testMovie);
        
        assertEquals(2, dailySales.size());
    }

    @Test
    void testGetSalesByCityForMovie() {
        Theatre mumbaiTheatre = theatreRepository.save(new Theatre("Mumbai Theatre", "Mumbai", 5, 500));
        Theatre delhiTheatre = theatreRepository.save(new Theatre("Delhi Theatre", "Delhi", 4, 400));

        ticketSalesRepository.save(createTicketSales(testMovie, mumbaiTheatre, LocalDate.now(), 100, new BigDecimal("20000")));
        ticketSalesRepository.save(createTicketSales(testMovie, delhiTheatre, LocalDate.now(), 150, new BigDecimal("30000")));

        List<Object[]> citySales = ticketSalesRepository.getSalesByCityForMovie(testMovie);
        
        assertEquals(2, citySales.size());
    }

    @Test
    void testGetTopTheatresByMovie() {
        Theatre highRevenue = theatreRepository.save(new Theatre("High Revenue Theatre", "Mumbai", 10, 1000));
        Theatre lowRevenue = theatreRepository.save(new Theatre("Low Revenue Theatre", "Delhi", 3, 300));

        ticketSalesRepository.save(createTicketSales(testMovie, highRevenue, LocalDate.now(), 500, new BigDecimal("100000")));
        ticketSalesRepository.save(createTicketSales(testMovie, lowRevenue, LocalDate.now(), 50, new BigDecimal("10000")));

        List<Object[]> topTheatres = ticketSalesRepository.getTopTheatresByMovie(testMovie);
        
        assertEquals(2, topTheatres.size());
        assertEquals("High Revenue Theatre", topTheatres.get(0)[0]);
    }

    private TicketSales createTicketSales(Movie movie, Theatre theatre, LocalDate date, int tickets, BigDecimal grossRevenue) {
        TicketSales sales = new TicketSales();
        sales.setMovie(movie);
        sales.setTheatre(theatre);
        sales.setSalesDate(date);
        sales.setTotalTickets(tickets);
        sales.setGrossRevenue(grossRevenue);
        return sales;
    }
}
