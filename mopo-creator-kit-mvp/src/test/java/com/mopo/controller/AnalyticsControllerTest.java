package com.mopo.controller;

import com.mopo.entity.Movie;
import com.mopo.entity.Theatre;
import com.mopo.entity.TicketSales;
import com.mopo.entity.User;
import com.mopo.entity.UserRole;
import com.mopo.repository.MovieRatingRepository;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.PiracyReportRepository;
import com.mopo.repository.TheatreRepository;
import com.mopo.repository.TicketSalesRepository;
import com.mopo.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class AnalyticsControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private TheatreRepository theatreRepository;

    @Autowired
    private TicketSalesRepository ticketSalesRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private MovieRatingRepository movieRatingRepository;

    @Autowired
    private PiracyReportRepository piracyReportRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User b2bUser;
    private Movie testMovie;
    private Theatre testTheatre;

    @BeforeEach
    void setUp() {
        ticketSalesRepository.deleteAll();
        movieRatingRepository.deleteAll();
        piracyReportRepository.deleteAll();
        movieRepository.deleteAll();
        theatreRepository.deleteAll();
        userRepository.deleteAll();

        b2bUser = new User("Studio Admin", "studio@mopo.com", passwordEncoder.encode("password"), UserRole.B2B_USER, "Warner Bros");
        userRepository.save(b2bUser);

        testMovie = movieRepository.save(new Movie("Test Movie", "A great movie", "/img/poster.jpg", LocalDate.of(2024, 6, 1)));
        testTheatre = theatreRepository.save(new Theatre("Test Theatre", "Mumbai", 5, 500));
    }

    // ============ Box Office Tests ============

    @Test
    void testBoxOfficeDashboardRequiresAuthentication() throws Exception {
        mockMvc.perform(get("/b2b/analytics/box-office"))
                .andExpect(status().is3xxRedirection());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testBoxOfficeDashboard() throws Exception {
        mockMvc.perform(get("/b2b/analytics/box-office"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/box-office"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("movies"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testBoxOfficeDashboardDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/analytics/box-office"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieBoxOffice() throws Exception {
        // Add some sales data so the template renders properly
        TicketSales sales = new TicketSales();
        sales.setMovie(testMovie);
        sales.setTheatre(testTheatre);
        sales.setSalesDate(LocalDate.now());
        sales.setTotalTickets(100);
        sales.setGrossRevenue(new BigDecimal("20000"));
        sales.setNetRevenue(new BigDecimal("10000"));
        sales.setOccupancyPercentage(75.0);
        ticketSalesRepository.save(sales);

        mockMvc.perform(get("/b2b/analytics/box-office/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/box-office-detail"))
                .andExpect(model().attributeExists("movie"))
                .andExpect(model().attributeExists("analytics"))
                .andExpect(model().attributeExists("salesHistory"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieBoxOfficeNotFound() throws Exception {
        mockMvc.perform(get("/b2b/analytics/box-office/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/box-office"));
    }

    // ============ Piracy Detection Tests ============

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testPiracyDashboard() throws Exception {
        mockMvc.perform(get("/b2b/analytics/piracy"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/piracy"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("movies"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMoviePiracy() throws Exception {
        mockMvc.perform(get("/b2b/analytics/piracy/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/piracy-detail"))
                .andExpect(model().attributeExists("movie"))
                .andExpect(model().attributeExists("reports"))
                .andExpect(model().attributeExists("statistics"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMoviePiracyNotFound() throws Exception {
        mockMvc.perform(get("/b2b/analytics/piracy/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/piracy"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testScanForPiracy() throws Exception {
        mockMvc.perform(post("/b2b/analytics/piracy/" + testMovie.getId() + "/scan")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/piracy/" + testMovie.getId()))
                .andExpect(flash().attributeExists("success"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testScanForPiracyWithAdditionalQuery() throws Exception {
        mockMvc.perform(post("/b2b/analytics/piracy/" + testMovie.getId() + "/scan")
                        .with(csrf())
                        .param("additionalQuery", "HD download"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/piracy/" + testMovie.getId()))
                .andExpect(flash().attributeExists("success"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testExportPiracyReport() throws Exception {
        mockMvc.perform(get("/b2b/analytics/piracy/" + testMovie.getId() + "/export"))
                .andExpect(status().isOk())
                .andExpect(header().exists("Content-Disposition"))
                .andExpect(content().contentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"));
    }

    // ============ Movie Talk Tests ============

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieTalkDashboard() throws Exception {
        mockMvc.perform(get("/b2b/analytics/movie-talk"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/movie-talk"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("movies"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieTalkDetail() throws Exception {
        // First fetch ratings to populate the data
        mockMvc.perform(post("/b2b/analytics/movie-talk/" + testMovie.getId() + "/refresh")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection());

        mockMvc.perform(get("/b2b/analytics/movie-talk/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/movie-talk-detail"))
                .andExpect(model().attributeExists("movie"))
                .andExpect(model().attributeExists("ratings"))
                .andExpect(model().attributeExists("summary"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieTalkDetailNotFound() throws Exception {
        mockMvc.perform(get("/b2b/analytics/movie-talk/999"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/movie-talk"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testRefreshRatings() throws Exception {
        mockMvc.perform(post("/b2b/analytics/movie-talk/" + testMovie.getId() + "/refresh")
                        .with(csrf()))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/b2b/analytics/movie-talk/" + testMovie.getId()))
                .andExpect(flash().attributeExists("success"));
    }

    // ============ Unified Dashboard Tests ============

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testUnifiedDashboard() throws Exception {
        mockMvc.perform(get("/b2b/analytics"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/dashboard"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("movies"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testUnifiedDashboardWithMovies() throws Exception {
        // Add some sales data
        TicketSales sales = new TicketSales();
        sales.setMovie(testMovie);
        sales.setTheatre(testTheatre);
        sales.setSalesDate(LocalDate.now());
        sales.setTotalTickets(100);
        sales.setGrossRevenue(new BigDecimal("20000"));
        ticketSalesRepository.save(sales);

        mockMvc.perform(get("/b2b/analytics"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/dashboard"))
                .andExpect(model().attributeExists("selectedMovie"))
                .andExpect(model().attributeExists("boxOfficeAnalytics"))
                .andExpect(model().attributeExists("piracyStats"))
                .andExpect(model().attributeExists("movieTalkSummary"));
    }

    // ============ API Endpoint Tests ============

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testGetBoxOfficeDataApi() throws Exception {
        mockMvc.perform(get("/b2b/analytics/api/box-office/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testGetPiracyDataApi() throws Exception {
        mockMvc.perform(get("/b2b/analytics/api/piracy/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testGetMovieTalkDataApi() throws Exception {
        mockMvc.perform(get("/b2b/analytics/api/movie-talk/" + testMovie.getId()))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"));
    }

    // ============ Movie Search & Import Tests ============

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testMovieSearchPage() throws Exception {
        mockMvc.perform(get("/b2b/analytics/movies/search"))
                .andExpect(status().isOk())
                .andExpect(view().name("b2b/analytics/movie-search"))
                .andExpect(model().attributeExists("user"))
                .andExpect(model().attributeExists("tmdbConfigured"))
                .andExpect(model().attributeExists("movies"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testSearchTmdbMoviesApiReturnsEmptyWhenNotConfigured() throws Exception {
        mockMvc.perform(get("/b2b/analytics/api/movies/search")
                        .param("query", "Pushpa"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("application/json"))
                .andExpect(content().json("[]"));
    }

    @Test
    @WithMockUser(username = "studio@mopo.com", roles = "B2B_USER")
    void testImportMovieFailsWhenNotConfigured() throws Exception {
        mockMvc.perform(post("/b2b/analytics/movies/import")
                        .with(csrf())
                        .param("tmdbId", "1005331"))
                .andExpect(status().is3xxRedirection())
                .andExpect(flash().attributeExists("error"));
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testMovieSearchDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/analytics/movies/search"))
                .andExpect(status().isForbidden());
    }

    // ============ Access Control Tests ============

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testPiracyDashboardDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/analytics/piracy"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testMovieTalkDashboardDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/analytics/movie-talk"))
                .andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "fan@mopo.com", roles = "B2C_USER")
    void testUnifiedDashboardDeniedForB2CUser() throws Exception {
        mockMvc.perform(get("/b2b/analytics"))
                .andExpect(status().isForbidden());
    }
}
