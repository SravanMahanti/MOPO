package com.mopo;

import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.CampaignService;
import com.mopo.service.NotificationService;
import org.springframework.boot.CommandLineRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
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
                          NotificationRepository notificationRepository,
                          CampaignRepository campaignRepository,
                          CampaignService campaignService,
                          FanRewardRepository fanRewardRepository,
                          MoviePollRepository moviePollRepository,
                          DiscussionThreadRepository discussionThreadRepository,
                          FanTheoryRepository fanTheoryRepository,
                          BehindTheScenesRepository behindTheScenesRepository,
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
                pushpa2.setTmdbId(1005331);
                pushpa2.setImdbId("tt15433956");
                pushpa2.setTmdbRating(8.4);
                pushpa2.setTmdbVoteCount(5200);
                pushpa2.setPopularity(95.0);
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

                // Seed additional movies for B2C discovery
                Movie rrr = new Movie();
                rrr.setTitle("RRR");
                rrr.setDescription("A fictitious story about two legendary revolutionaries and their journey away from home before they started fighting for their country in the 1920s.");
                rrr.setPosterUrl("https://m.media-amazon.com/images/M/MV5BOGEzYTI2ZTMtMTRlYi00NTM4LTliNDAtNGY2ZjFhMjY3ZTNiXkEyXkFqcGc@._V1_.jpg");
                rrr.setTrailerUrl("https://www.youtube.com/watch?v=f_vbAtFSEc0");
                rrr.setGenre("Action, Drama");
                rrr.setLanguage("Telugu");
                rrr.setDirector("S.S. Rajamouli");
                rrr.setProducer("D.V.V. Danayya");
                rrr.setCast("N.T. Rama Rao Jr., Ram Charan, Ajay Devgn, Alia Bhatt");
                rrr.setReleaseDate(LocalDate.of(2022, 3, 25));
                rrr.setRuntimeMinutes(187);
                rrr.setCertification("UA");
                rrr.setTmdbRating(7.8);
                rrr.setTmdbVoteCount(3800);
                rrr.setPopularity(85.0);
                movieRepository.save(rrr);

                Movie baahubali2 = new Movie();
                baahubali2.setTitle("Baahubali 2: The Conclusion");
                baahubali2.setDescription("When Shiva, the son of Bahubali, learns about his heritage, he begins to look for answers. His story is juxtaposed with past events that unfolded in the Mahishmati Kingdom.");
                baahubali2.setPosterUrl("https://m.media-amazon.com/images/M/MV5BOGVhMGMyNjUtODcxYS00ODFjLTk0YzgtN2Y5YTg4YzgzNmIyXkEyXkFqcGc@._V1_.jpg");
                baahubali2.setGenre("Action, Drama, Fantasy");
                baahubali2.setLanguage("Telugu");
                baahubali2.setDirector("S.S. Rajamouli");
                baahubali2.setProducer("Shobu Yarlagadda, Prasad Devineni");
                baahubali2.setCast("Prabhas, Rana Daggubati, Anushka Shetty");
                baahubali2.setReleaseDate(LocalDate.of(2017, 4, 28));
                baahubali2.setRuntimeMinutes(167);
                baahubali2.setCertification("UA");
                baahubali2.setTmdbRating(7.4);
                baahubali2.setTmdbVoteCount(2900);
                baahubali2.setPopularity(72.0);
                movieRepository.save(baahubali2);

                Movie kgf2 = new Movie();
                kgf2.setTitle("KGF: Chapter 2");
                kgf2.setDescription("In the blood-soaked Kolar Gold Fields, Rocky's name strikes fear into his foes. While his allies look up to him, the government sees him as a threat to law and order.");
                kgf2.setPosterUrl("https://m.media-amazon.com/images/M/MV5BNjI5ZjNhNWUtZGRhOS00MWY4LWI1NmQtM2M2MzFhODVlZTRhXkEyXkFqcGc@._V1_.jpg");
                kgf2.setGenre("Action, Drama, Thriller");
                kgf2.setLanguage("Kannada");
                kgf2.setDirector("Prashanth Neel");
                kgf2.setProducer("Vijay Kiragandur");
                kgf2.setCast("Yash, Sanjay Dutt, Raveena Tandon");
                kgf2.setReleaseDate(LocalDate.of(2022, 4, 14));
                kgf2.setRuntimeMinutes(168);
                kgf2.setCertification("UA");
                kgf2.setTmdbRating(7.5);
                kgf2.setTmdbVoteCount(1500);
                kgf2.setPopularity(68.0);
                movieRepository.save(kgf2);

                Movie jawan = new Movie();
                jawan.setTitle("Jawan");
                jawan.setDescription("A man is driven by a personal vendetta to rectify the wrongs in society, while keeping a promise to his mother. An emotional roller-coaster of action and drama.");
                jawan.setPosterUrl("https://m.media-amazon.com/images/M/MV5BYjk2MDc1YzAtYmI1NC00ZDkzLWFjY2UtMTliN2I0NTVjMzA5XkEyXkFqcGc@._V1_.jpg");
                jawan.setGenre("Action, Thriller");
                jawan.setLanguage("Hindi");
                jawan.setDirector("Atlee");
                jawan.setProducer("Gauri Khan");
                jawan.setCast("Shah Rukh Khan, Nayanthara, Vijay Sethupathi");
                jawan.setReleaseDate(LocalDate.of(2023, 9, 7));
                jawan.setRuntimeMinutes(169);
                jawan.setCertification("UA");
                jawan.setTmdbRating(7.1);
                jawan.setTmdbVoteCount(1200);
                jawan.setPopularity(60.0);
                movieRepository.save(jawan);

                Movie animal = new Movie();
                animal.setTitle("Animal");
                animal.setDescription("The son of a wealthy businessman follows a path of violence after his father is targeted by an assassination attempt.");
                animal.setPosterUrl("https://m.media-amazon.com/images/M/MV5BNGVlYjI5ZTEtZWZmYS00NjA0LThlNDAtMWQ3NjYwNTg2ZTkzXkEyXkFqcGc@._V1_.jpg");
                animal.setGenre("Action, Crime, Drama");
                animal.setLanguage("Hindi");
                animal.setDirector("Sandeep Reddy Vanga");
                animal.setProducer("Bhushan Kumar, Pranay Reddy Vanga");
                animal.setCast("Ranbir Kapoor, Anil Kapoor, Bobby Deol, Rashmika Mandanna");
                animal.setReleaseDate(LocalDate.of(2023, 12, 1));
                animal.setRuntimeMinutes(201);
                animal.setCertification("A");
                animal.setTmdbRating(6.8);
                animal.setTmdbVoteCount(800);
                animal.setPopularity(55.0);
                movieRepository.save(animal);

                Movie vikram = new Movie();
                vikram.setTitle("Vikram");
                vikram.setDescription("A special agent investigates a series of murders linked to a masked vigilante while navigating a dangerous underworld drug network.");
                vikram.setPosterUrl("https://m.media-amazon.com/images/M/MV5BMmJhYTYxMGEtNjQ5NS00MWZiLWEwN2QtYjdkMDc4ZjU4NTFiXkEyXkFqcGc@._V1_.jpg");
                vikram.setGenre("Action, Thriller");
                vikram.setLanguage("Tamil");
                vikram.setDirector("Lokesh Kanagaraj");
                vikram.setProducer("Kamal Haasan, R. Mahendran");
                vikram.setCast("Kamal Haasan, Vijay Sethupathi, Fahadh Faasil");
                vikram.setReleaseDate(LocalDate.of(2022, 6, 3));
                vikram.setRuntimeMinutes(174);
                vikram.setCertification("UA");
                vikram.setTmdbRating(7.6);
                vikram.setTmdbVoteCount(1100);
                vikram.setPopularity(62.0);
                movieRepository.save(vikram);

                Movie pathaan = new Movie();
                pathaan.setTitle("Pathaan");
                pathaan.setDescription("An Indian spy takes on the leader of a group of mercenaries who have nefarious plans to attack India.");
                pathaan.setPosterUrl("https://m.media-amazon.com/images/M/MV5BM2Q3NTU0NzAtMTE3Ni00YTcxLThlY2ItYTFjNGQ4NDE3YWU0XkEyXkFqcGc@._V1_.jpg");
                pathaan.setGenre("Action, Adventure, Thriller");
                pathaan.setLanguage("Hindi");
                pathaan.setDirector("Siddharth Anand");
                pathaan.setProducer("Aditya Chopra");
                pathaan.setCast("Shah Rukh Khan, Deepika Padukone, John Abraham");
                pathaan.setReleaseDate(LocalDate.of(2023, 1, 25));
                pathaan.setRuntimeMinutes(146);
                pathaan.setCertification("UA");
                pathaan.setTmdbRating(6.9);
                pathaan.setTmdbVoteCount(900);
                pathaan.setPopularity(58.0);
                movieRepository.save(pathaan);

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

            // Seed demo notifications for B2C fan user
            User fan = userRepository.findByEmail("fan@mopo.com").orElse(null);
            if (fan != null && notificationRepository.countByUserIdAndIsReadFalse(fan.getId()) == 0
                    && notificationRepository.findByUserIdOrderByCreatedAtDesc(fan.getId()).isEmpty()) {

                Notification n1 = new Notification(fan, "NEW_PROMOTION",
                        "New Promotion: Pushpa 2: The Rule",
                        "The Wildfire is back! Get exclusive premiere tickets for the biggest blockbuster of 2024.",
                        "/b2c/promotions/1", "fas fa-ticket-alt text-warning");
                n1.setCreatedAt(LocalDateTime.now().minusHours(2));
                notificationRepository.save(n1);

                Notification n2 = new Notification(fan, "RELEASE_REMINDER",
                        "RRR is now streaming!",
                        "A movie on your watchlist is now available. Don't miss it!",
                        "/b2c/movies/2", "fas fa-calendar-check text-success");
                n2.setCreatedAt(LocalDateTime.now().minusHours(5));
                notificationRepository.save(n2);

                Notification n3 = new Notification(fan, "CONTEST_WINNER",
                        "You won: Pushpa 2 Premiere Tickets Giveaway",
                        "Congratulations! You've won 2 premiere tickets for Pushpa 2: The Rule. Check the details.",
                        "/b2c/dashboard", "fas fa-trophy text-warning");
                n3.setCreatedAt(LocalDateTime.now().minusHours(12));
                notificationRepository.save(n3);

                Notification n4 = new Notification(fan, "MOVIE_UPDATE",
                        "Baahubali 2: The Conclusion \u2014 Update",
                        "New behind-the-scenes footage has been released! Watch the exclusive making video.",
                        "/b2c/movies/3", "fas fa-film text-primary");
                n4.setCreatedAt(LocalDateTime.now().minusDays(1));
                notificationRepository.save(n4);

                Notification n5 = new Notification(fan, "NEW_FOLLOWER",
                        "Demo Studio started following you",
                        "You have a new follower! Check out their profile.",
                        "/b2c/fans/1", "fas fa-user-plus text-info");
                n5.setCreatedAt(LocalDateTime.now().minusDays(1).minusHours(3));
                notificationRepository.save(n5);

                Notification n6 = new Notification(fan, "NEW_PROMOTION",
                        "New Promotion: Indra",
                        "Get a 2-for-1 ticket offer for the opening weekend.",
                        "/b2c/promotions/3", "fas fa-ticket-alt text-warning");
                n6.setCreatedAt(LocalDateTime.now().minusDays(2));
                n6.setIsRead(true);
                notificationRepository.save(n6);

                Notification n7 = new Notification(fan, "MOVIE_UPDATE",
                        "KGF: Chapter 2 \u2014 Update",
                        "KGF: Chapter 2 has crossed 1000 Cr worldwide box office! A milestone achievement.",
                        "/b2c/movies/4", "fas fa-film text-primary");
                n7.setCreatedAt(LocalDateTime.now().minusDays(3));
                n7.setIsRead(true);
                notificationRepository.save(n7);

                Notification n8 = new Notification(fan, "RELEASE_REMINDER",
                        "Jawan releases tomorrow!",
                        "A movie on your watchlist is releasing soon. Book your tickets now!",
                        "/b2c/movies/5", "fas fa-calendar-check text-success");
                n8.setCreatedAt(LocalDateTime.now().minusDays(4));
                n8.setIsRead(true);
                notificationRepository.save(n8);
            }

            // Seed Campaigns
            if (campaignRepository.count() == 0) {
                User studio = userRepository.findByEmail("studio@mopo.com").orElse(null);
                Movie pushpaForCampaign = movieRepository.findByTitleContainingIgnoreCase("Pushpa 2")
                        .stream().findFirst().orElse(null);
                Movie rrrForCampaign = movieRepository.findByTitleContainingIgnoreCase("RRR")
                        .stream().findFirst().orElse(null);

                if (studio != null) {
                    Campaign c1 = new Campaign();
                    c1.setTitle("Meet Allu Arjun at AMB Cinemas");
                    c1.setDescription("Win a chance to meet the Pushpa star in person! Enter the campaign, share with friends, and earn entries for a once-in-a-lifetime experience at AMB Cinemas, Hyderabad.");
                    c1.setCampaignType(CampaignType.MEET_AND_GREET);
                    c1.setPrizeDescription("In-person meet & greet with Allu Arjun at AMB Cinemas Hyderabad, plus a signed poster");
                    c1.setImageUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
                    c1.setCreatedBy(studio);
                    c1.setMovie(pushpaForCampaign);
                    c1.setWinnerSelectionMethod(WinnerSelectionMethod.RANDOM_DRAW);
                    c1.setWinnerCount(3);
                    c1.setGeoRestriction("Hyderabad, Telangana");
                    c1.setStartDate(LocalDateTime.now().minusDays(5));
                    c1.setEndDate(LocalDateTime.now().plusDays(10));
                    c1.setStatus(CampaignStatus.ACTIVE);
                    campaignService.createCampaign(c1, List.of(
                            EntryActionType.ONE_CLICK_ENTER,
                            EntryActionType.SHARE_WHATSAPP,
                            EntryActionType.SHARE_INSTAGRAM,
                            EntryActionType.SHARE_TWITTER,
                            EntryActionType.REFER_FRIEND,
                            EntryActionType.WRITE_REVIEW
                    ));

                    Campaign c2 = new Campaign();
                    c2.setTitle("Win Premiere Tickets for Pushpa 3");
                    c2.setDescription("Be among the first to watch Pushpa 3! Win VIP premiere tickets. Share with friends to earn more entries.");
                    c2.setCampaignType(CampaignType.PREMIERE_TICKETS);
                    c2.setPrizeDescription("2 VIP premiere tickets per winner for the Pushpa 3 premiere night");
                    c2.setImageUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
                    c2.setCreatedBy(studio);
                    c2.setMovie(pushpaForCampaign);
                    c2.setWinnerSelectionMethod(WinnerSelectionMethod.RANDOM_DRAW);
                    c2.setWinnerCount(10);
                    c2.setStartDate(LocalDateTime.now().minusDays(2));
                    c2.setEndDate(LocalDateTime.now().plusDays(14));
                    c2.setStatus(CampaignStatus.ACTIVE);
                    campaignService.createCampaign(c2, List.of(
                            EntryActionType.ONE_CLICK_ENTER,
                            EntryActionType.SHARE_WHATSAPP,
                            EntryActionType.SHARE_TWITTER,
                            EntryActionType.WATCH_TRAILER,
                            EntryActionType.DAILY_CHECK_IN
                    ));

                    Campaign c3 = new Campaign();
                    c3.setTitle("RRR Signed Poster Giveaway");
                    c3.setDescription("Win a poster signed by the entire cast of RRR! Limited edition collectible.");
                    c3.setCampaignType(CampaignType.SIGNED_MERCHANDISE);
                    c3.setPrizeDescription("Poster signed by NTR Jr., Ram Charan, and S.S. Rajamouli");
                    c3.setImageUrl("https://m.media-amazon.com/images/M/MV5BOGEzYTI2ZTMtMTRlYi00NTM4LTliNDAtNGY2ZjFhMjY3ZTNiXkEyXkFqcGc@._V1_.jpg");
                    c3.setCreatedBy(studio);
                    c3.setMovie(rrrForCampaign);
                    c3.setWinnerSelectionMethod(WinnerSelectionMethod.MOST_ENTRIES);
                    c3.setWinnerCount(5);
                    c3.setStartDate(LocalDateTime.now().minusDays(20));
                    c3.setEndDate(LocalDateTime.now().minusDays(3));
                    c3.setStatus(CampaignStatus.ENDED);
                    campaignService.createCampaign(c3, List.of(
                            EntryActionType.ONE_CLICK_ENTER,
                            EntryActionType.SHARE_WHATSAPP,
                            EntryActionType.WRITE_REVIEW,
                            EntryActionType.COMPLETE_QUIZ
                    ));

                    Campaign c4 = new Campaign();
                    c4.setTitle("Exclusive Pushpa 3 Teaser Access");
                    c4.setDescription("Be one of the first fans to see the Pushpa 3 teaser, 24 hours before anyone else!");
                    c4.setCampaignType(CampaignType.EARLY_TRAILER_ACCESS);
                    c4.setPrizeDescription("Exclusive early access to the Pushpa 3 teaser trailer");
                    c4.setCreatedBy(studio);
                    c4.setMovie(pushpaForCampaign);
                    c4.setWinnerSelectionMethod(WinnerSelectionMethod.RANDOM_DRAW);
                    c4.setWinnerCount(50);
                    c4.setStatus(CampaignStatus.DRAFT);
                    campaignService.createCampaign(c4, List.of(
                            EntryActionType.ONE_CLICK_ENTER,
                            EntryActionType.SHARE_INSTAGRAM
                    ));
                }
            }

            // Seed Fan Rewards
            if (fanRewardRepository.count() == 0) {
                fanRewardRepository.save(new FanReward(
                        "Profile Highlight", "Get a highlighted border on your profile for 30 days",
                        "fa-user-circle", 50, "PROFILE"));
                fanRewardRepository.save(new FanReward(
                        "Custom Badge", "Unlock an exclusive 'Early Adopter' badge on your profile",
                        "fa-certificate", 100, "BADGE"));
                fanRewardRepository.save(new FanReward(
                        "Priority Access", "Get early access to new movie trailers for 7 days",
                        "fa-bolt", 200, "EXCLUSIVE"));
                fanRewardRepository.save(new FanReward(
                        "VIP Flair", "Earn a gold VIP indicator next to your name for 30 days",
                        "fa-crown", 350, "PROFILE"));
                fanRewardRepository.save(new FanReward(
                        "Exclusive Wallpaper Pack", "Download exclusive MOPO movie wallpapers",
                        "fa-images", 150, "EXCLUSIVE"));
                fanRewardRepository.save(new FanReward(
                        "Movie Quiz Master", "Unlock access to exclusive weekly movie trivia quizzes",
                        "fa-question-circle", 250, "EXCLUSIVE"));
                fanRewardRepository.save(new FanReward(
                        "Hall of Fame", "Get permanently featured on the MOPO Hall of Fame page",
                        "fa-star", 500, "VIP"));
                fanRewardRepository.save(new FanReward(
                        "Meet & Greet Entry", "One bonus entry into the next Meet & Greet campaign",
                        "fa-ticket-alt", 750, "VIP"));
            }

            // Seed community content (polls, discussions, theories, BTS)
            if (moviePollRepository.count() == 0) {
                User studioUser = userRepository.findByEmail("studio@mopo.com").orElse(null);
                User fanUser = userRepository.findByEmail("fan@mopo.com").orElse(null);
                List<Movie> allMovies = movieRepository.findAll();

                if (studioUser != null && fanUser != null && !allMovies.isEmpty()) {
                    Movie firstMovie = allMovies.get(0);
                    Movie secondMovie = allMovies.size() > 1 ? allMovies.get(1) : firstMovie;
                    Movie thirdMovie = allMovies.size() > 2 ? allMovies.get(2) : firstMovie;

                    // Polls
                    MoviePoll poll1 = new MoviePoll(fanUser, "Will " + firstMovie.getTitle() + " cross 1000 Cr worldwide?", "PREDICTION");
                    poll1.setMovie(firstMovie);
                    poll1.setEndsAt(LocalDateTime.now().plusDays(14));
                    poll1.addOption("Yes, easily!", 0);
                    poll1.addOption("Close, but not quite", 1);
                    poll1.addOption("No way", 2);
                    moviePollRepository.save(poll1);

                    MoviePoll poll2 = new MoviePoll(fanUser, "Best Telugu film of 2024?", "BEST_OF");
                    poll2.addOption(firstMovie.getTitle(), 0);
                    if (allMovies.size() > 1) poll2.addOption(secondMovie.getTitle(), 1);
                    if (allMovies.size() > 2) poll2.addOption(thirdMovie.getTitle(), 2);
                    poll2.addOption("Other", allMovies.size() > 2 ? 3 : allMovies.size());
                    moviePollRepository.save(poll2);

                    MoviePoll poll3 = new MoviePoll(fanUser, firstMovie.getTitle() + " vs " + secondMovie.getTitle() + " -- which had better action sequences?", "VERSUS");
                    poll3.addOption(firstMovie.getTitle(), 0);
                    poll3.addOption(secondMovie.getTitle(), 1);
                    poll3.addOption("Both equally great", 2);
                    moviePollRepository.save(poll3);

                    // Discussions
                    DiscussionThread disc1 = new DiscussionThread(fanUser,
                            "What made " + firstMovie.getTitle() + " a cultural phenomenon?",
                            "I've been thinking about why this movie connected with audiences on such a deep level. Beyond the action and star power, there's something about the themes of struggle and ambition that resonated across language barriers. What do you think made it so special?",
                            "DEBATE");
                    disc1.setMovie(firstMovie);
                    discussionThreadRepository.save(disc1);

                    DiscussionThread disc2 = new DiscussionThread(fanUser,
                            "Underrated Indian films that deserve more recognition",
                            "Let's talk about films that didn't get the box office numbers they deserved but are genuinely brilliant. I'll start -- there are so many gems in regional cinema that fly under the radar. Drop your picks below!",
                            "GENERAL");
                    discussionThreadRepository.save(disc2);

                    DiscussionThread disc3 = new DiscussionThread(fanUser,
                            "The evolution of Indian action cinema",
                            "From classic Bollywood fight scenes to the global-scale VFX spectacles we see today. Films like " + secondMovie.getTitle() + " and " + thirdMovie.getTitle() + " have completely redefined what Indian action looks like. Where do you think we go from here?",
                            "REVIEW");
                    disc3.setMovie(secondMovie);
                    disc3.setIsPinned(true);
                    discussionThreadRepository.save(disc3);

                    DiscussionThread disc4 = new DiscussionThread(fanUser,
                            "Which upcoming sequel are you most excited for?",
                            "2025 and 2026 are packed with sequels. Which one are you counting down the days for? Share your most anticipated film and why!",
                            "QUESTION");
                    discussionThreadRepository.save(disc4);

                    // Fan Theories
                    FanTheory theory1 = new FanTheory(fanUser, firstMovie,
                            "The hidden meaning behind the title",
                            "I think the title isn't just a character name -- it's a metaphor for the entire struggle of the underclass in Indian society. The protagonist represents the aspirational energy of millions who refuse to accept their place in the hierarchy. Here's my detailed analysis of the symbolism throughout the film...\n\nFirst, notice how the color palette shifts from earthy tones to bold reds as the character gains power. This mirrors the journey from obscurity to dominance.\n\nSecond, the recurring motif of fire isn't just about destruction -- it represents transformation and rebirth.",
                            false);
                    fanTheoryRepository.save(theory1);

                    FanTheory theory2 = new FanTheory(fanUser, secondMovie,
                            "Connection between the historical events and the film's timeline",
                            "After rewatching " + secondMovie.getTitle() + " multiple times, I noticed several deliberate parallels to real historical events that the filmmakers wove into the narrative. The timeline of key scenes corresponds almost exactly to actual dates. Here's my breakdown...\n\nI believe this was intentional by the director to ground the fantastical elements in real history, making the emotional impact even stronger.",
                            true);
                    theory2.setLikeCount(12);
                    fanTheoryRepository.save(theory2);

                    FanTheory theory3 = new FanTheory(fanUser, thirdMovie,
                            "The sequel will reveal a major plot twist",
                            "Based on subtle clues planted throughout " + thirdMovie.getTitle() + ", I'm convinced the sequel will reveal that one of the supporting characters has been secretly working against the protagonist the entire time. Here are the 5 pieces of evidence I've gathered from rewatching frame by frame...",
                            true);
                    theory3.setLikeCount(7);
                    fanTheoryRepository.save(theory3);

                    // Behind the Scenes
                    BehindTheScenes bts1 = new BehindTheScenes(firstMovie, studioUser,
                            "Making of the climax sequence",
                            "Go behind the scenes of the jaw-dropping climax that took 45 days to shoot. See how the stunt team choreographed the most complex action sequence in Indian cinema history.",
                            "VIDEO", null, firstMovie.getPosterUrl(), true);
                    behindTheScenesRepository.save(bts1);

                    BehindTheScenes bts2 = new BehindTheScenes(secondMovie, studioUser,
                            "Director's commentary on the VFX work",
                            "The director reveals how the team created photorealistic visual effects on an Indian film budget, and the creative decisions that made " + secondMovie.getTitle() + " a visual masterpiece.",
                            "INTERVIEW", null, secondMovie.getPosterUrl(), false);
                    behindTheScenesRepository.save(bts2);

                    BehindTheScenes bts3 = new BehindTheScenes(firstMovie, studioUser,
                            "Cast rehearsal footage",
                            "Rare rehearsal footage showing the lead actors preparing for their intense confrontation scenes. Watch how the chemistry was built through weeks of preparation.",
                            "VIDEO", null, firstMovie.getPosterUrl(), false);
                    behindTheScenesRepository.save(bts3);

                    BehindTheScenes bts4 = new BehindTheScenes(thirdMovie, studioUser,
                            "Costume design and art direction deep dive",
                            "An exclusive look at how the costume designer created over 200 unique outfits and the art team built massive sets that defined the visual identity of " + thirdMovie.getTitle() + ".",
                            "ARTICLE", null, thirdMovie.getPosterUrl(), true);
                    behindTheScenesRepository.save(bts4);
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
