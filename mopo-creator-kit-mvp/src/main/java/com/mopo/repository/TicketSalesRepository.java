package com.mopo.repository;

import com.mopo.entity.TicketSales;
import com.mopo.entity.Movie;
import com.mopo.entity.Theatre;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDate;
import java.util.List;
import java.math.BigDecimal;

@Repository
public interface TicketSalesRepository extends JpaRepository<TicketSales, Long> {
    
    List<TicketSales> findByMovie(Movie movie);
    
    List<TicketSales> findByTheatre(Theatre theatre);
    
    List<TicketSales> findByMovieAndSalesDateBetween(Movie movie, LocalDate startDate, LocalDate endDate);
    
    List<TicketSales> findByMovieOrderBySalesDateAsc(Movie movie);
    
    List<TicketSales> findByMovieOrderBySalesDateDesc(Movie movie);
    
    @Query("SELECT SUM(t.totalTickets) FROM TicketSales t WHERE t.movie = :movie")
    Long getTotalTicketsByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT SUM(t.grossRevenue) FROM TicketSales t WHERE t.movie = :movie")
    BigDecimal getTotalGrossRevenueByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT SUM(t.netRevenue) FROM TicketSales t WHERE t.movie = :movie")
    BigDecimal getTotalNetRevenueByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT t.salesDate, SUM(t.totalTickets), SUM(t.grossRevenue) FROM TicketSales t WHERE t.movie = :movie GROUP BY t.salesDate ORDER BY t.salesDate")
    List<Object[]> getDailySalesSummaryByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT t.theatre.city, SUM(t.totalTickets), SUM(t.grossRevenue) FROM TicketSales t WHERE t.movie = :movie GROUP BY t.theatre.city")
    List<Object[]> getSalesByCityForMovie(@Param("movie") Movie movie);
    
    @Query("SELECT t.theatre.name, SUM(t.totalTickets), SUM(t.grossRevenue) FROM TicketSales t WHERE t.movie = :movie GROUP BY t.theatre.name ORDER BY SUM(t.grossRevenue) DESC")
    List<Object[]> getTopTheatresByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT AVG(t.occupancyPercentage) FROM TicketSales t WHERE t.movie = :movie")
    Double getAverageOccupancyByMovie(@Param("movie") Movie movie);
    
    @Query("SELECT COUNT(DISTINCT t.theatre) FROM TicketSales t WHERE t.movie = :movie")
    Long getUniqueTheatreCountByMovie(@Param("movie") Movie movie);
}
