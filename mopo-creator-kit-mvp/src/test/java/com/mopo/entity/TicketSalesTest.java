package com.mopo.entity;

import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.*;

class TicketSalesTest {

    @Test
    void testDefaultConstructor() {
        TicketSales sales = new TicketSales();
        
        assertNull(sales.getId());
        assertNull(sales.getMovie());
        assertNull(sales.getTheatre());
        assertNull(sales.getSalesDate());
        
        // Default values should be set
        assertEquals(0, sales.getRegularTickets());
        assertEquals(0, sales.getPremiumTickets());
        assertEquals(0, sales.getVipTickets());
        assertEquals(0, sales.getChildTickets());
        assertEquals(0, sales.getSeniorTickets());
        assertEquals(BigDecimal.ZERO, sales.getRegularRevenue());
        assertEquals(BigDecimal.ZERO, sales.getPremiumRevenue());
        assertEquals(BigDecimal.ZERO, sales.getVipRevenue());
        assertEquals(BigDecimal.ZERO, sales.getChildRevenue());
        assertEquals(BigDecimal.ZERO, sales.getSeniorRevenue());
        assertEquals(0, sales.getTotalTickets());
        assertEquals(BigDecimal.ZERO, sales.getGrossRevenue());
        assertEquals(BigDecimal.ZERO, sales.getNetRevenue());
        assertNotNull(sales.getReportedAt());
    }

    @Test
    void testSettersAndGetters() {
        TicketSales sales = new TicketSales();
        Movie movie = new Movie("Test Movie", "Description", null, LocalDate.now());
        Theatre theatre = new Theatre("Test Theatre", "Mumbai", 5, 500);
        LocalDate salesDate = LocalDate.of(2024, 6, 15);
        LocalDateTime reportedAt = LocalDateTime.of(2024, 6, 15, 10, 30);
        
        sales.setId(1L);
        sales.setMovie(movie);
        sales.setTheatre(theatre);
        sales.setSalesDate(salesDate);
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
        sales.setTotalTickets(210);
        sales.setGrossRevenue(new BigDecimal("51000"));
        sales.setNetRevenue(new BigDecimal("25500"));
        sales.setNumberOfShows(5);
        sales.setOccupancyPercentage(75.5);
        sales.setReportedAt(reportedAt);
        
        assertEquals(1L, sales.getId());
        assertEquals(movie, sales.getMovie());
        assertEquals(theatre, sales.getTheatre());
        assertEquals(salesDate, sales.getSalesDate());
        assertEquals(100, sales.getRegularTickets());
        assertEquals(50, sales.getPremiumTickets());
        assertEquals(20, sales.getVipTickets());
        assertEquals(30, sales.getChildTickets());
        assertEquals(10, sales.getSeniorTickets());
        assertEquals(new BigDecimal("20000"), sales.getRegularRevenue());
        assertEquals(new BigDecimal("15000"), sales.getPremiumRevenue());
        assertEquals(new BigDecimal("10000"), sales.getVipRevenue());
        assertEquals(new BigDecimal("4500"), sales.getChildRevenue());
        assertEquals(new BigDecimal("1500"), sales.getSeniorRevenue());
        assertEquals(210, sales.getTotalTickets());
        assertEquals(new BigDecimal("51000"), sales.getGrossRevenue());
        assertEquals(new BigDecimal("25500"), sales.getNetRevenue());
        assertEquals(5, sales.getNumberOfShows());
        assertEquals(75.5, sales.getOccupancyPercentage());
        assertEquals(reportedAt, sales.getReportedAt());
    }

    @Test
    void testReportedAtIsSetOnCreation() {
        LocalDateTime before = LocalDateTime.now();
        TicketSales sales = new TicketSales();
        LocalDateTime after = LocalDateTime.now();
        
        assertNotNull(sales.getReportedAt());
        assertTrue(!sales.getReportedAt().isBefore(before));
        assertTrue(!sales.getReportedAt().isAfter(after));
    }

    @Test
    void testOccupancyPercentage() {
        TicketSales sales = new TicketSales();
        sales.setOccupancyPercentage(100.0);
        assertEquals(100.0, sales.getOccupancyPercentage());
        
        sales.setOccupancyPercentage(0.0);
        assertEquals(0.0, sales.getOccupancyPercentage());
        
        sales.setOccupancyPercentage(50.5);
        assertEquals(50.5, sales.getOccupancyPercentage());
    }
}
