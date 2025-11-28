package com.mopo.service;

import com.mopo.entity.Movie;
import com.mopo.entity.Theatre;
import com.mopo.entity.TicketSales;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.TheatreRepository;
import com.mopo.repository.TicketSalesRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class BoxOfficeService {

    private final MovieRepository movieRepository;
    private final TheatreRepository theatreRepository;
    private final TicketSalesRepository ticketSalesRepository;

    public BoxOfficeService(MovieRepository movieRepository, TheatreRepository theatreRepository,
                            TicketSalesRepository ticketSalesRepository) {
        this.movieRepository = movieRepository;
        this.theatreRepository = theatreRepository;
        this.ticketSalesRepository = ticketSalesRepository;
    }

    public List<Movie> getAllMovies() {
        return movieRepository.findAllOrderByReleaseDateDesc();
    }

    public Optional<Movie> getMovieById(Long id) {
        return movieRepository.findById(id);
    }

    @Transactional
    public Movie saveMovie(Movie movie) {
        return movieRepository.save(movie);
    }

    public List<Theatre> getAllTheatres() {
        return theatreRepository.findByIsActiveTrue();
    }

    @Transactional
    public Theatre saveTheatre(Theatre theatre) {
        return theatreRepository.save(theatre);
    }

    @Transactional
    public TicketSales recordSales(TicketSales sales) {
        // Calculate totals
        int totalTickets = (sales.getRegularTickets() != null ? sales.getRegularTickets() : 0) +
                          (sales.getPremiumTickets() != null ? sales.getPremiumTickets() : 0) +
                          (sales.getVipTickets() != null ? sales.getVipTickets() : 0) +
                          (sales.getChildTickets() != null ? sales.getChildTickets() : 0) +
                          (sales.getSeniorTickets() != null ? sales.getSeniorTickets() : 0);
        sales.setTotalTickets(totalTickets);

        BigDecimal grossRevenue = BigDecimal.ZERO;
        if (sales.getRegularRevenue() != null) grossRevenue = grossRevenue.add(sales.getRegularRevenue());
        if (sales.getPremiumRevenue() != null) grossRevenue = grossRevenue.add(sales.getPremiumRevenue());
        if (sales.getVipRevenue() != null) grossRevenue = grossRevenue.add(sales.getVipRevenue());
        if (sales.getChildRevenue() != null) grossRevenue = grossRevenue.add(sales.getChildRevenue());
        if (sales.getSeniorRevenue() != null) grossRevenue = grossRevenue.add(sales.getSeniorRevenue());
        sales.setGrossRevenue(grossRevenue);

        // Producer typically gets 50-55% of net, theatre gets rest
        // For simplicity, net revenue = 50% of gross
        sales.setNetRevenue(grossRevenue.multiply(BigDecimal.valueOf(0.50)));

        return ticketSalesRepository.save(sales);
    }

    public Map<String, Object> getBoxOfficeAnalytics(Long movieId) {
        Map<String, Object> analytics = new HashMap<>();
        
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return analytics;
        }
        
        Movie movie = movieOpt.get();
        analytics.put("movie", movie);

        // Total metrics
        Long totalTickets = ticketSalesRepository.getTotalTicketsByMovie(movie);
        BigDecimal totalGross = ticketSalesRepository.getTotalGrossRevenueByMovie(movie);
        BigDecimal totalNet = ticketSalesRepository.getTotalNetRevenueByMovie(movie);
        Double avgOccupancy = ticketSalesRepository.getAverageOccupancyByMovie(movie);
        Long theatreCount = ticketSalesRepository.getUniqueTheatreCountByMovie(movie);

        analytics.put("totalTickets", totalTickets != null ? totalTickets : 0L);
        analytics.put("totalGrossRevenue", totalGross != null ? totalGross : BigDecimal.ZERO);
        analytics.put("totalNetRevenue", totalNet != null ? totalNet : BigDecimal.ZERO);
        analytics.put("averageOccupancy", avgOccupancy != null ? avgOccupancy : 0.0);
        analytics.put("theatreCount", theatreCount != null ? theatreCount : 0L);

        // Daily sales for chart
        List<Object[]> dailySales = ticketSalesRepository.getDailySalesSummaryByMovie(movie);
        List<String> dates = new ArrayList<>();
        List<Long> dailyTickets = new ArrayList<>();
        List<BigDecimal> dailyRevenue = new ArrayList<>();
        
        for (Object[] row : dailySales) {
            dates.add(row[0].toString());
            dailyTickets.add(((Number) row[1]).longValue());
            dailyRevenue.add((BigDecimal) row[2]);
        }
        
        analytics.put("chartDates", dates);
        analytics.put("chartTickets", dailyTickets);
        analytics.put("chartRevenue", dailyRevenue);

        // City breakdown
        List<Object[]> citySales = ticketSalesRepository.getSalesByCityForMovie(movie);
        List<Map<String, Object>> cityBreakdown = new ArrayList<>();
        for (Object[] row : citySales) {
            Map<String, Object> cityData = new HashMap<>();
            cityData.put("city", row[0]);
            cityData.put("tickets", ((Number) row[1]).longValue());
            cityData.put("revenue", row[2]);
            cityBreakdown.add(cityData);
        }
        analytics.put("cityBreakdown", cityBreakdown);

        // Top theatres
        List<Object[]> topTheatres = ticketSalesRepository.getTopTheatresByMovie(movie);
        List<Map<String, Object>> theatreRankings = new ArrayList<>();
        int rank = 1;
        for (Object[] row : topTheatres) {
            if (rank > 10) break; // Top 10 only
            Map<String, Object> theatreData = new HashMap<>();
            theatreData.put("rank", rank++);
            theatreData.put("name", row[0]);
            theatreData.put("tickets", ((Number) row[1]).longValue());
            theatreData.put("revenue", row[2]);
            theatreRankings.add(theatreData);
        }
        analytics.put("topTheatres", theatreRankings);

        // Calculate days since release
        if (movie.getReleaseDate() != null) {
            long daysSinceRelease = LocalDate.now().toEpochDay() - movie.getReleaseDate().toEpochDay();
            analytics.put("daysSinceRelease", daysSinceRelease > 0 ? daysSinceRelease : 0);
            
            // Calculate average per day
            if (daysSinceRelease > 0 && totalGross != null) {
                BigDecimal avgPerDay = totalGross.divide(BigDecimal.valueOf(daysSinceRelease), 2, RoundingMode.HALF_UP);
                analytics.put("averagePerDay", avgPerDay);
            }
        }

        return analytics;
    }

    public List<TicketSales> getSalesHistory(Long movieId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            return new ArrayList<>();
        }
        return ticketSalesRepository.findByMovieOrderBySalesDateDesc(movieOpt.get());
    }

    // Format revenue in Indian numbering (Crores, Lakhs)
    public String formatIndianCurrency(BigDecimal amount) {
        if (amount == null) return "₹0";
        
        double value = amount.doubleValue();
        if (value >= 10000000) { // 1 Crore = 10 million
            return String.format("₹%.2f Cr", value / 10000000);
        } else if (value >= 100000) { // 1 Lakh = 100 thousand
            return String.format("₹%.2f L", value / 100000);
        } else if (value >= 1000) {
            return String.format("₹%.2f K", value / 1000);
        } else {
            return String.format("₹%.0f", value);
        }
    }
}
