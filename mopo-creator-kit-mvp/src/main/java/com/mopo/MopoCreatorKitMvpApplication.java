package com.mopo;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Random;

@SpringBootApplication
public class MopoCreatorKitMvpApplication {

    public static void main(String[] args) {
        SpringApplication.run(MopoCreatorKitMvpApplication.class, args);
    }

    @Bean
    CommandLineRunner init(UserRepository userRepository, 
                          PromotionRepository promotionRepository, 
                          MovieRepository movieRepository,
                          TheatreRepository theatreRepository,
                          TicketSalesRepository ticketSalesRepository,
                          MovieRatingRepository movieRatingRepository,
                          PiracyReportRepository piracyReportRepository,
                          PasswordEncoder passwordEncoder) {
        return args -> {
            // Create demo B2B user (Studio)
            if (!userRepository.existsByEmail("studio@mopo.com")) {
                userRepository.save(new User(
                    "Demo Studio",
                    "studio@mopo.com",
                    passwordEncoder.encode("studio123"),
                    UserRole.B2B_USER,
                    "Mythri Movie Makers"
                ));
            }

            // Create demo B2C user (Fan)
            if (!userRepository.existsByEmail("fan@mopo.com")) {
                userRepository.save(new User(
                    "Demo Fan",
                    "fan@mopo.com",
                    passwordEncoder.encode("pass123"),
                    UserRole.B2C_USER,
                    null
                ));
            }

            // Seed promotions if empty
            if (promotionRepository.count() == 0) {
                promotionRepository.save(new Promotion(
                    "Pushpa 2: The Rule",
                    "The Wildfire is back! Get exclusive premiere tickets for the biggest blockbuster of 2024.",
                    "https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg"
                ));
                promotionRepository.save(new Promotion(
                    "Sci-Fi Adventure",
                    "Join the contest to win merchandise from the movie.",
                    "/img/martian.svg"
                ));
                promotionRepository.save(new Promotion(
                    "Indra",
                    "Get a 2-for-1 ticket offer for the opening weekend.",
                    "/img/indra.jpeg"
                ));
            }

            // Seed Movies for Box Office Analytics
            if (movieRepository.count() == 0) {
                Movie pushpa2 = new Movie();
                pushpa2.setTitle("Pushpa 2: The Rule");
                pushpa2.setDescription("Pushpa Raj returns in this sequel to continue his rise in the world of red sandalwood smuggling, while facing off against nemesis Bhanwar Singh Shekhawat and navigating treacherous alliances.");
                pushpa2.setPosterUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
                pushpa2.setTrailerUrl("https://www.youtube.com/watch?v=Q1NKMPhP8PY");
                pushpa2.setGenre("Action, Drama, Thriller");
                pushpa2.setLanguage("Telugu");
                pushpa2.setDirector("Sukumar");
                pushpa2.setProducer("Naveen Yerneni, Yalamanchili Ravi Shankar");
                pushpa2.setCast("Allu Arjun, Rashmika Mandanna, Fahadh Faasil");
                pushpa2.setReleaseDate(LocalDate.of(2024, 12, 5));
                pushpa2.setRuntimeMinutes(200);
                pushpa2.setCertification("UA");
                pushpa2.setBudget(BigDecimal.valueOf(50000000000L)); // 500 Cr
                pushpa2.setBannerUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
                pushpa2 = movieRepository.save(pushpa2);

                // Seed Theatres
                Theatre[] theatres = {
                    createTheatre("PVR ICON", "Hyderabad", "Telangana", 6, 1200),
                    createTheatre("INOX Megaplex", "Mumbai", "Maharashtra", 8, 1600),
                    createTheatre("Prasads IMAX", "Hyderabad", "Telangana", 4, 800),
                    createTheatre("AMB Cinemas", "Hyderabad", "Telangana", 5, 1000),
                    createTheatre("PVR Phoenix", "Bangalore", "Karnataka", 7, 1400),
                    createTheatre("Cinepolis", "Chennai", "Tamil Nadu", 6, 1200),
                    createTheatre("Raj Mandir", "Jaipur", "Rajasthan", 1, 1300),
                    createTheatre("Fun Cinemas", "Delhi", "Delhi", 8, 1800),
                    createTheatre("SPI Sathyam", "Chennai", "Tamil Nadu", 5, 1100),
                    createTheatre("PVR Nexus", "Kolkata", "West Bengal", 6, 1200)
                };
                
                for (Theatre t : theatres) {
                    theatreRepository.save(t);
                }

                // Seed Ticket Sales Data (simulating 15 days of sales)
                Random random = new Random(42); // Fixed seed for reproducible demo data
                LocalDate releaseDate = LocalDate.of(2024, 12, 5);
                
                for (int day = 0; day < 15; day++) {
                    LocalDate salesDate = releaseDate.plusDays(day);
                    
                    for (Theatre theatre : theatreRepository.findAll()) {
                        TicketSales sales = new TicketSales();
                        sales.setMovie(pushpa2);
                        sales.setTheatre(theatre);
                        sales.setSalesDate(salesDate);
                        
                        // Day 1 has highest sales, gradually decreasing but with weekend spikes
                        double dayMultiplier = Math.max(0.3, 1.0 - (day * 0.05));
                        boolean isWeekend = (salesDate.getDayOfWeek().getValue() >= 6);
                        if (isWeekend) dayMultiplier *= 1.5;
                        
                        int baseTickets = (int)(theatre.getTotalSeats() * dayMultiplier * (0.7 + random.nextDouble() * 0.3));
                        
                        // Distribute across categories
                        sales.setRegularTickets((int)(baseTickets * 0.5));
                        sales.setPremiumTickets((int)(baseTickets * 0.25));
                        sales.setVipTickets((int)(baseTickets * 0.1));
                        sales.setChildTickets((int)(baseTickets * 0.08));
                        sales.setSeniorTickets((int)(baseTickets * 0.07));
                        
                        // Calculate revenue (prices in INR)
                        sales.setRegularRevenue(BigDecimal.valueOf(sales.getRegularTickets() * 250L));
                        sales.setPremiumRevenue(BigDecimal.valueOf(sales.getPremiumTickets() * 450L));
                        sales.setVipRevenue(BigDecimal.valueOf(sales.getVipTickets() * 750L));
                        sales.setChildRevenue(BigDecimal.valueOf(sales.getChildTickets() * 150L));
                        sales.setSeniorRevenue(BigDecimal.valueOf(sales.getSeniorTickets() * 200L));
                        
                        int totalTickets = sales.getRegularTickets() + sales.getPremiumTickets() + 
                                          sales.getVipTickets() + sales.getChildTickets() + sales.getSeniorTickets();
                        sales.setTotalTickets(totalTickets);
                        
                        BigDecimal grossRevenue = sales.getRegularRevenue()
                            .add(sales.getPremiumRevenue())
                            .add(sales.getVipRevenue())
                            .add(sales.getChildRevenue())
                            .add(sales.getSeniorRevenue());
                        sales.setGrossRevenue(grossRevenue);
                        sales.setNetRevenue(grossRevenue.multiply(BigDecimal.valueOf(0.55))); // 55% producer share
                        
                        sales.setNumberOfShows(4 + random.nextInt(4)); // 4-7 shows
                        sales.setOccupancyPercentage(70.0 + (random.nextDouble() * 25)); // 70-95%
                        sales.setReportedAt(LocalDateTime.now());
                        
                        ticketSalesRepository.save(sales);
                    }
                }

                // Seed Movie Ratings
                createRating(movieRatingRepository, pushpa2, "IMDb", 8.4, "8.4/10", 125000, 5200,
                    "Allu Arjun delivers a powerhouse performance that cements his superstar status.", "POSITIVE",
                    "https://www.imdb.com/title/tt15433956/");
                
                createRating(movieRatingRepository, pushpa2, "Rotten Tomatoes", 8.5, "85%", 95, 75,
                    "A visceral, visually stunning sequel that surpasses its predecessor in every way.", "POSITIVE",
                    "https://www.rottentomatoes.com/m/pushpa_2_the_rule");
                
                createRating(movieRatingRepository, pushpa2, "BookMyShow", 9.2, "9.2/10", 85000, 3500,
                    "Blockbuster entertainment! Mass appeal with incredible action sequences.", "POSITIVE",
                    "https://in.bookmyshow.com/movies/pushpa-2-the-rule/");
                
                createRating(movieRatingRepository, pushpa2, "Google Users", 9.4, "4.7/5", 45000, null,
                    "Audiences are absolutely loving it! Strong word of mouth across all regions.", "POSITIVE",
                    "https://www.google.com/search?q=pushpa+2+movie");
                
                MovieRating twitterRating = new MovieRating();
                twitterRating.setMovie(pushpa2);
                twitterRating.setSource("Twitter/X");
                twitterRating.setSocialMentions(250000L);
                twitterRating.setSocialSentiment("92% Positive");
                twitterRating.setSummary("#Pushpa2TheRule trending worldwide! #Pushpa2Review breaking records.");
                twitterRating.setIsTrending(true);
                twitterRating.setTrendingRank(1);
                twitterRating.setSentiment("POSITIVE");
                twitterRating.setSourceUrl("https://twitter.com/search?q=Pushpa2");
                movieRatingRepository.save(twitterRating);

                // Seed some Piracy Reports
                String[] piracySites = {"1337x.to", "tamilrockers.ws", "movierulz.com", "filmyzilla.com", "mp4moviez.net"};
                String[] contentTypes = {"TORRENT", "STREAMING", "DOWNLOAD", "CAM_PRINT"};
                String[] riskLevels = {"HIGH", "MEDIUM"};
                
                for (int i = 0; i < 8; i++) {
                    PiracyReport report = new PiracyReport();
                    report.setMovie(pushpa2);
                    report.setSearchQuery("Pushpa 2 download");
                    report.setWebsiteName(piracySites[i % piracySites.length]);
                    report.setWebsiteUrl("https://" + piracySites[i % piracySites.length] + "/pushpa-2-download-hd");
                    report.setPageTitle("Pushpa 2: The Rule (2024) Full Movie Download HD");
                    report.setDescription("Illegal copy of Pushpa 2 available for " + contentTypes[i % contentTypes.length].toLowerCase());
                    report.setContentType(contentTypes[i % contentTypes.length]);
                    report.setRiskLevel(riskLevels[i % riskLevels.length]);
                    report.setDetectionSource("Automated Web Scan");
                    report.setIsActive(true);
                    report.setDetectedAt(LocalDateTime.now().minusHours(random.nextInt(72)));
                    piracyReportRepository.save(report);
                }
            }
        };
    }

    private Theatre createTheatre(String name, String city, String state, int screens, int seats) {
        Theatre theatre = new Theatre();
        theatre.setName(name);
        theatre.setCity(city);
        theatre.setState(state);
        theatre.setCountry("India");
        theatre.setTotalScreens(screens);
        theatre.setTotalSeats(seats);
        theatre.setIsActive(true);
        return theatre;
    }

    private void createRating(MovieRatingRepository repo, Movie movie, String source, double rating, 
                             String originalRating, int totalRatings, Integer totalReviews, 
                             String summary, String sentiment, String url) {
        MovieRating r = new MovieRating();
        r.setMovie(movie);
        r.setSource(source);
        r.setRating(rating);
        r.setOriginalRating(originalRating);
        r.setTotalRatings(totalRatings);
        r.setTotalReviews(totalReviews);
        r.setSummary(summary);
        r.setSentiment(sentiment);
        r.setSourceUrl(url);
        repo.save(r);
    }
}
