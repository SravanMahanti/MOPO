package com.mopo.config;

import com.mopo.entity.*;
import com.mopo.repository.*;
import com.mopo.service.CampaignAnalyticsService;
import com.mopo.service.CampaignService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * Seeds demo data for LOCAL DEVELOPMENT ONLY.
 *
 * <ul>
 *   <li>Active only on the {@code dev} Spring profile AND when
 *       {@code mopo.demo.seed-data=true}. Default is OFF in every other
 *       profile (including prod).</li>
 *   <li>Demo users are created ONLY when {@code MOPO_DEMO_PASSWORD} is set
 *       (min 12 chars). No known/default passwords exist anywhere in this class.</li>
 *   <li>Existing users are NEVER modified: no password resets, no role changes.</li>
 *   <li>There is NO admin account here. The initial admin is created by
 *       {@link AdminBootstrap} from {@code MOPO_ADMIN_EMAIL} /
 *       {@code MOPO_ADMIN_PASSWORD} only.</li>
 * </ul>
 */
@Component
@Profile("dev")
@ConditionalOnProperty(name = "mopo.demo.seed-data", havingValue = "true", matchIfMissing = false)
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    /** Dev-only demo password (env MOPO_DEMO_PASSWORD). Blank = no demo users are created. */
    @Value("${mopo.demo.password:}")
    private String demoPassword;

    private final UserRepository userRepository;
    private final PromotionRepository promotionRepository;
    private final MovieRepository movieRepository;
    private final TheatreRepository theatreRepository;
    private final TicketSalesRepository ticketSalesRepository;
    private final MovieRatingRepository movieRatingRepository;
    private final PiracyReportRepository piracyReportRepository;
    private final NotificationRepository notificationRepository;
    private final CampaignRepository campaignRepository;
    private final CampaignEntryRepository campaignEntryRepository;
    private final CampaignService campaignService;
    private final CampaignAnalyticsService campaignAnalyticsService;
    private final FanRewardRepository fanRewardRepository;
    private final MoviePollRepository moviePollRepository;
    private final DiscussionThreadRepository discussionThreadRepository;
    private final FanTheoryRepository fanTheoryRepository;
    private final BehindTheScenesRepository behindTheScenesRepository;
    private final SceneReactionRepository sceneReactionRepository;
    private final PasswordEncoder passwordEncoder;

    public DemoDataSeeder(UserRepository userRepository,
                          PromotionRepository promotionRepository,
                          MovieRepository movieRepository,
                          TheatreRepository theatreRepository,
                          TicketSalesRepository ticketSalesRepository,
                          MovieRatingRepository movieRatingRepository,
                          PiracyReportRepository piracyReportRepository,
                          NotificationRepository notificationRepository,
                          CampaignRepository campaignRepository,
                          CampaignEntryRepository campaignEntryRepository,
                          CampaignService campaignService,
                          CampaignAnalyticsService campaignAnalyticsService,
                          FanRewardRepository fanRewardRepository,
                          MoviePollRepository moviePollRepository,
                          DiscussionThreadRepository discussionThreadRepository,
                          FanTheoryRepository fanTheoryRepository,
                          BehindTheScenesRepository behindTheScenesRepository,
                          SceneReactionRepository sceneReactionRepository,
                          PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.promotionRepository = promotionRepository;
        this.movieRepository = movieRepository;
        this.theatreRepository = theatreRepository;
        this.ticketSalesRepository = ticketSalesRepository;
        this.movieRatingRepository = movieRatingRepository;
        this.piracyReportRepository = piracyReportRepository;
        this.notificationRepository = notificationRepository;
        this.campaignRepository = campaignRepository;
        this.campaignEntryRepository = campaignEntryRepository;
        this.campaignService = campaignService;
        this.campaignAnalyticsService = campaignAnalyticsService;
        this.fanRewardRepository = fanRewardRepository;
        this.moviePollRepository = moviePollRepository;
        this.discussionThreadRepository = discussionThreadRepository;
        this.fanTheoryRepository = fanTheoryRepository;
        this.behindTheScenesRepository = behindTheScenesRepository;
        this.sceneReactionRepository = sceneReactionRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    public void run(String... args) {
        log.warn("Demo data seeding is ENABLED (dev profile only). Never enable in production.");

        // Movie catalog seeding does not need users and is safe to run on its own.
        seedMoviesAndRelatedData();

        if (demoPassword == null || demoPassword.isBlank()) {
            log.warn("MOPO_DEMO_PASSWORD is not set — skipping demo user creation and all "
                    + "user-dependent demo seeding (promotions, campaigns, community). "
                    + "Set a strong dev-only password to seed demo users.");
            return;
        }
        if (demoPassword.length() < 12) {
            throw new IllegalStateException(
                    "MOPO_DEMO_PASSWORD must be at least 12 characters when demo seeding is enabled");
        }

        User studio = seedDemoUsers();
        seedPromotions(studio);
        seedNotifications();
        seedCampaigns();
        seedCampaignAnalyticsDemoData();
        seedFanRewards();
        seedCommunityContent();
    }

    /**
     * Creates demo users if they do not already exist. Existing users are left
     * completely untouched — their passwords and roles are never reset here.
     * No admin account is created by this seeder (see AdminBootstrap).
     */
    private User seedDemoUsers() {
        User studio = createDemoUserIfAbsent(
                "studio@mopo.com",
                "Demo Studio",
                UserRole.B2B_USER,
                "Mythri Movie Makers");
        createDemoUserIfAbsent("fan@mopo.com", "Demo Fan", UserRole.B2C_USER, null);
        return studio;
    }

    private User createDemoUserIfAbsent(
            String email,
            String name,
            UserRole role,
            String companyName) {
        Optional<User> opt = userRepository.findByEmail(email);
        if (opt.isPresent()) {
            log.info("Demo user {} already exists — leaving it untouched", email);
            return opt.get();
        }
        User created = companyName != null
                ? new User(name, email, passwordEncoder.encode(demoPassword), role, companyName)
                : new User(name, email, passwordEncoder.encode(demoPassword), role);
        log.info("Created demo user: {}", email);
        return userRepository.save(created);
    }

    private void seedPromotions(User studio) {
        if (promotionRepository.count() == 0) {
            Promotion p1 = new Promotion(
                    "Pushpa 2: The Rule",
                    "The Wildfire is back! Get exclusive premiere tickets for the biggest blockbuster of 2024.",
                    "https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
            p1.setOwner(studio);
            // P3: seed data is demo content, so it ships published (as
            // before P3, when every promotion showed on the public feed).
            p1.setPublished(true);
            promotionRepository.save(p1);

            Promotion p2 = new Promotion("Sci-Fi Adventure",
                    "Join the contest to win merchandise from the movie.", "/img/martian.svg");
            p2.setOwner(studio);
            p2.setPublished(true);
            promotionRepository.save(p2);

            Promotion p3 = new Promotion("Indra",
                    "Get a 2-for-1 ticket offer for the opening weekend.", "/img/indra.jpeg");
            p3.setOwner(studio);
            p3.setPublished(true);
            promotionRepository.save(p3);
        }
    }

    private void seedMoviesAndRelatedData() {
        if (movieRepository.count() == 0) {
            Movie pushpa2 = createPushpa2();
            pushpa2 = movieRepository.save(pushpa2);

            seedTheatresAndTicketSales(pushpa2);
            seedMovieRatings(pushpa2);
            seedPiracyReports(pushpa2);
        }
        // Idempotent: fills catalog even if DB already had movies (e.g. partial import).
        seedRegionalBlockbustersIfAbsent();
        seedInternationalCatalogForB2cAiIfAbsent();
        seedB2cAiSampleReactions();
    }

    /** Skip insert when title already exists (exact match). Uses existsByTitle so duplicate rows do not crash. */
    private void saveMovieIfAbsent(Movie movie) {
        if (movie.getTitle() == null || movie.getTitle().isBlank()) {
            return;
        }
        if (movieRepository.existsByTitle(movie.getTitle())) {
            return;
        }
        movieRepository.save(movie);
        log.info("Demo catalog: added movie \"{}\"", movie.getTitle());
    }

    private Movie createPushpa2() {
        Movie m = new Movie();
        m.setTitle("Pushpa 2: The Rule");
        m.setDescription("Pushpa Raj returns in this sequel to continue his rise in the world of red sandalwood smuggling, while facing off against nemesis Bhanwar Singh Shekhawat and navigating treacherous alliances.");
        m.setPosterUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
        m.setTrailerUrl("https://www.youtube.com/watch?v=Q1NKMPhP8PY");
        m.setGenre("Action, Drama, Thriller");
        m.setLanguage("Telugu");
        m.setDirector("Sukumar");
        m.setProducer("Naveen Yerneni, Yalamanchili Ravi Shankar");
        m.setCast("Allu Arjun, Rashmika Mandanna, Fahadh Faasil");
        m.setReleaseDate(LocalDate.of(2024, 12, 5));
        m.setRuntimeMinutes(200);
        m.setCertification("UA");
        m.setBudget(BigDecimal.valueOf(50000000000L));
        m.setBannerUrl(m.getPosterUrl());
        m.setTmdbId(1005331);
        m.setImdbId("tt15433956");
        m.setTmdbRating(8.4);
        m.setTmdbVoteCount(5200);
        m.setPopularity(95.0);
        return m;
    }

    private void seedTheatresAndTicketSales(Movie pushpa2) {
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

        Random random = new Random(42);
        LocalDate releaseDate = LocalDate.of(2024, 12, 5);

        for (int day = 0; day < 15; day++) {
            LocalDate salesDate = releaseDate.plusDays(day);
            for (Theatre theatre : theatreRepository.findAll()) {
                TicketSales sales = new TicketSales();
                sales.setMovie(pushpa2);
                sales.setTheatre(theatre);
                sales.setSalesDate(salesDate);

                double dayMultiplier = Math.max(0.3, 1.0 - (day * 0.05));
                boolean isWeekend = (salesDate.getDayOfWeek().getValue() >= 6);
                if (isWeekend) dayMultiplier *= 1.5;

                int baseTickets = (int) (theatre.getTotalSeats() * dayMultiplier * (0.7 + random.nextDouble() * 0.3));
                sales.setRegularTickets((int) (baseTickets * 0.5));
                sales.setPremiumTickets((int) (baseTickets * 0.25));
                sales.setVipTickets((int) (baseTickets * 0.1));
                sales.setChildTickets((int) (baseTickets * 0.08));
                sales.setSeniorTickets((int) (baseTickets * 0.07));
                sales.setRegularRevenue(BigDecimal.valueOf(sales.getRegularTickets() * 250L));
                sales.setPremiumRevenue(BigDecimal.valueOf(sales.getPremiumTickets() * 450L));
                sales.setVipRevenue(BigDecimal.valueOf(sales.getVipTickets() * 750L));
                sales.setChildRevenue(BigDecimal.valueOf(sales.getChildTickets() * 150L));
                sales.setSeniorRevenue(BigDecimal.valueOf(sales.getSeniorTickets() * 200L));

                int totalTickets = sales.getRegularTickets() + sales.getPremiumTickets()
                        + sales.getVipTickets() + sales.getChildTickets() + sales.getSeniorTickets();
                sales.setTotalTickets(totalTickets);

                BigDecimal grossRevenue = sales.getRegularRevenue()
                        .add(sales.getPremiumRevenue())
                        .add(sales.getVipRevenue())
                        .add(sales.getChildRevenue())
                        .add(sales.getSeniorRevenue());
                sales.setGrossRevenue(grossRevenue);
                sales.setNetRevenue(grossRevenue.multiply(BigDecimal.valueOf(0.55)));
                sales.setNumberOfShows(4 + random.nextInt(4));
                sales.setOccupancyPercentage(70.0 + (random.nextDouble() * 25));
                sales.setReportedAt(LocalDateTime.now());

                ticketSalesRepository.save(sales);
            }
        }
    }

    private void seedMovieRatings(Movie pushpa2) {
        createRating(pushpa2, "IMDb", 8.4, "8.4/10", 125000, 5200,
                "Allu Arjun delivers a powerhouse performance that cements his superstar status.", "POSITIVE",
                "https://www.imdb.com/title/tt15433956/");
        createRating(pushpa2, "Rotten Tomatoes", 8.5, "85%", 95, 75,
                "A visceral, visually stunning sequel that surpasses its predecessor in every way.", "POSITIVE",
                "https://www.rottentomatoes.com/m/pushpa_2_the_rule");
        createRating(pushpa2, "BookMyShow", 9.2, "9.2/10", 85000, 3500,
                "Blockbuster entertainment! Mass appeal with incredible action sequences.", "POSITIVE",
                "https://in.bookmyshow.com/movies/pushpa-2-the-rule/");
        createRating(pushpa2, "Google Users", 9.4, "4.7/5", 45000, null,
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
    }

    private void seedPiracyReports(Movie pushpa2) {
        String[] piracySites = {"1337x.to", "tamilrockers.ws", "movierulz.com", "filmyzilla.com", "mp4moviez.net"};
        String[] contentTypes = {"TORRENT", "STREAMING", "DOWNLOAD", "CAM_PRINT"};
        String[] riskLevels = {"HIGH", "MEDIUM"};
        Random random = new Random(42);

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

    private void seedRegionalBlockbustersIfAbsent() {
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
        saveMovieIfAbsent(rrr);

        Movie baahubali2 = new Movie();
        baahubali2.setTitle("Baahubali 2: The Conclusion");
        baahubali2.setDescription("When Shiva, the son of Bahubali, learns about his heritage, he begins to look for answers.");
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
        saveMovieIfAbsent(baahubali2);

        Movie kgf2 = new Movie();
        kgf2.setTitle("KGF: Chapter 2");
        kgf2.setDescription("In the blood-soaked Kolar Gold Fields, Rocky's name strikes fear into his foes.");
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
        saveMovieIfAbsent(kgf2);

        Movie jawan = new Movie();
        jawan.setTitle("Jawan");
        jawan.setDescription("A man is driven by a personal vendetta to rectify the wrongs in society.");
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
        saveMovieIfAbsent(jawan);

        Movie animal = new Movie();
        animal.setTitle("Animal");
        animal.setDescription("The son of a wealthy businessman follows a path of violence after his father is targeted.");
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
        saveMovieIfAbsent(animal);

        Movie vikram = new Movie();
        vikram.setTitle("Vikram");
        vikram.setDescription("A special agent investigates a series of murders linked to a masked vigilante.");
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
        saveMovieIfAbsent(vikram);

        Movie pathaan = new Movie();
        pathaan.setTitle("Pathaan");
        pathaan.setDescription("An Indian spy takes on the leader of a group of mercenaries who have nefarious plans.");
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
        saveMovieIfAbsent(pathaan);
    }

    /**
     * Extra English/international titles so mood-journey genre heuristics (comedy, drama, horror, etc.)
     * and mobile search always return something useful. All ratings &gt; 6.5 for MoodJourneyService filters.
     */
    private void seedInternationalCatalogForB2cAiIfAbsent() {
        Movie m;

        m = new Movie();
        m.setTitle("The Dark Knight");
        m.setDescription("Batman raises the stakes in his war on crime with the help of Lt. Jim Gordon and DA Harvey Dent.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/qJ2tW6WMUDux911r6m7haRef0WH.jpg");
        m.setGenre("Action, Crime, Drama, Thriller");
        m.setLanguage("English");
        m.setDirector("Christopher Nolan");
        m.setCast("Christian Bale, Heath Ledger, Aaron Eckhart");
        m.setReleaseDate(LocalDate.of(2008, 7, 18));
        m.setRuntimeMinutes(152);
        m.setCertification("PG-13");
        m.setTmdbRating(9.0);
        m.setPopularity(88.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Inception");
        m.setDescription("A thief who steals corporate secrets through dream-sharing technology is offered a chance at redemption.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/oYuLEt3zVCKq57qu2F8dT7NIa6f.jpg");
        m.setGenre("Action, Sci-Fi, Thriller");
        m.setLanguage("English");
        m.setDirector("Christopher Nolan");
        m.setCast("Leonardo DiCaprio, Joseph Gordon-Levitt, Ellen Page");
        m.setReleaseDate(LocalDate.of(2010, 7, 16));
        m.setRuntimeMinutes(148);
        m.setCertification("PG-13");
        m.setTmdbRating(8.8);
        m.setPopularity(86.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Interstellar");
        m.setDescription("Explorers travel through a wormhole in space in an attempt to ensure humanity's survival.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/gEU2QniE6E77NI6lCU6MxlNBvIx.jpg");
        m.setGenre("Adventure, Drama, Sci-Fi");
        m.setLanguage("English");
        m.setDirector("Christopher Nolan");
        m.setCast("Matthew McConaughey, Anne Hathaway, Jessica Chastain");
        m.setReleaseDate(LocalDate.of(2014, 11, 7));
        m.setRuntimeMinutes(169);
        m.setCertification("PG-13");
        m.setTmdbRating(8.7);
        m.setPopularity(84.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Dune");
        m.setDescription("A noble family becomes embroiled in a war for control over the galaxy's most valuable asset.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/d5NXSklXo0qyIYkgV94XAgMIckC.jpg");
        m.setGenre("Sci-Fi, Adventure, Drama");
        m.setLanguage("English");
        m.setDirector("Denis Villeneuve");
        m.setCast("Timothée Chalamet, Rebecca Ferguson, Oscar Isaac");
        m.setReleaseDate(LocalDate.of(2021, 10, 22));
        m.setRuntimeMinutes(155);
        m.setCertification("PG-13");
        m.setTmdbRating(8.0);
        m.setPopularity(82.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Get Out");
        m.setDescription("A young African-American visits his white girlfriend's parents for the weekend.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/tFXcEccSQMf3lfhfXKSU7iYX1mT.jpg");
        m.setGenre("Horror, Mystery, Thriller");
        m.setLanguage("English");
        m.setDirector("Jordan Peele");
        m.setCast("Daniel Kaluuya, Allison Williams, Bradley Whitford");
        m.setReleaseDate(LocalDate.of(2017, 2, 24));
        m.setRuntimeMinutes(104);
        m.setCertification("R");
        m.setTmdbRating(7.8);
        m.setPopularity(78.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Knives Out");
        m.setDescription("A detective investigates the death of a patriarch of an eccentric, combative family.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/pThyQovXQrw2n0l9zU9YCDyjs1.jpg");
        m.setGenre("Comedy, Crime, Drama, Mystery");
        m.setLanguage("English");
        m.setDirector("Rian Johnson");
        m.setCast("Daniel Craig, Ana de Armas, Chris Evans");
        m.setReleaseDate(LocalDate.of(2019, 11, 27));
        m.setRuntimeMinutes(130);
        m.setCertification("PG-13");
        m.setTmdbRating(7.9);
        m.setPopularity(76.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Bridesmaids");
        m.setDescription("Competition between the maid of honor and a bridesmaid over who is the bride's best friend.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/yWiL7hSzIXy4WrK69JhXGuQpj5m.jpg");
        m.setGenre("Comedy, Romance");
        m.setLanguage("English");
        m.setDirector("Paul Feig");
        m.setCast("Kristen Wiig, Maya Rudolph, Rose Byrne");
        m.setReleaseDate(LocalDate.of(2011, 5, 13));
        m.setRuntimeMinutes(125);
        m.setCertification("R");
        m.setTmdbRating(6.8);
        m.setPopularity(70.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Inside Out");
        m.setDescription("Young Riley is uprooted from her Midwest life when her father starts a new job in San Francisco.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/lRHE0vzfW05dut8fOkTbPPPWGkW.jpg");
        m.setGenre("Animation, Adventure, Comedy, Family");
        m.setLanguage("English");
        m.setDirector("Pete Docter");
        m.setCast("Amy Poehler, Bill Hader, Lewis Black");
        m.setReleaseDate(LocalDate.of(2015, 6, 19));
        m.setRuntimeMinutes(95);
        m.setCertification("PG");
        m.setTmdbRating(8.1);
        m.setPopularity(83.0);
        saveMovieIfAbsent(m);

        m = new Movie();
        m.setTitle("Spider-Man: Into the Spider-Verse");
        m.setDescription("Teen Miles Morales becomes Spider-Man of his reality, crossing paths with counterparts from other dimensions.");
        m.setPosterUrl("https://image.tmdb.org/t/p/w500/iiZZdoQBEKCvmpDwC1ZSyOw4tVe.jpg");
        m.setGenre("Animation, Action, Adventure, Sci-Fi");
        m.setLanguage("English");
        m.setDirector("Bob Persichetti, Peter Ramsey, Rodney Rothman");
        m.setCast("Shameik Moore, Jake Johnson, Hailee Steinfeld");
        m.setReleaseDate(LocalDate.of(2018, 12, 14));
        m.setRuntimeMinutes(117);
        m.setCertification("PG");
        m.setTmdbRating(8.4);
        m.setPopularity(81.0);
        saveMovieIfAbsent(m);
    }

    /**
     * Pre-populates scene reactions for the demo fan on a flagship title so Scene Vibes heatmap
     * and director alignment are testable before recording live taps.
     */
    private void seedB2cAiSampleReactions() {
        User fan = userRepository.findByEmail("fan@mopo.com").orElse(null);
        if (fan == null) {
            return;
        }
        Movie movie = movieRepository.findFirstByTitleOrderByIdAsc("Pushpa 2: The Rule")
                .or(() -> movieRepository.findAll().stream().findFirst())
                .orElse(null);
        if (movie == null) {
            return;
        }
        if (sceneReactionRepository.countByMovieId(movie.getId()) > 0) {
            return;
        }
        LocalDateTime base = LocalDateTime.now().minusDays(1);
        recordSample(fan.getId(), movie.getId(), 120, SceneReaction.Emotion.TENSE, base);
        recordSample(fan.getId(), movie.getId(), 900, SceneReaction.Emotion.EXCITED, base.plusMinutes(2));
        recordSample(fan.getId(), movie.getId(), 2100, SceneReaction.Emotion.HAPPY, base.plusMinutes(4));
        recordSample(fan.getId(), movie.getId(), 3600, SceneReaction.Emotion.SAD, base.plusMinutes(6));
        recordSample(fan.getId(), movie.getId(), 4800, SceneReaction.Emotion.EXCITED, base.plusMinutes(8));
        recordSample(fan.getId(), movie.getId(), 6000, SceneReaction.Emotion.SCARED, base.plusMinutes(10));
        recordSample(fan.getId(), movie.getId(), 7200, SceneReaction.Emotion.HAPPY, base.plusMinutes(12));
        log.info("Demo B2C AI: seeded {} sample scene reactions for movie id {}", 7, movie.getId());
    }

    private void recordSample(Long userId, Long movieId, int ts, SceneReaction.Emotion emotion, LocalDateTime at) {
        SceneReaction r = new SceneReaction();
        r.setMovieId(movieId);
        r.setUserId(userId);
        r.setTimestampSeconds(ts);
        r.setEmotion(emotion);
        r.setCreatedAt(at);
        sceneReactionRepository.save(r);
    }

    private void seedNotifications() {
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
                    "Congratulations! You've won 2 premiere tickets for Pushpa 2: The Rule.",
                    "/b2c/dashboard", "fas fa-trophy text-warning");
            n3.setCreatedAt(LocalDateTime.now().minusHours(12));
            notificationRepository.save(n3);

            Notification n4 = new Notification(fan, "MOVIE_UPDATE",
                    "Baahubali 2: The Conclusion \u2014 Update",
                    "New behind-the-scenes footage has been released!",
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
                    "KGF: Chapter 2 has crossed 1000 Cr worldwide box office!",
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
    }

    private void seedCampaigns() {
        if (campaignRepository.count() == 0) {
            User studio = userRepository.findByEmail("studio@mopo.com").orElse(null);
            Movie pushpaForCampaign = movieRepository.findByTitleContainingIgnoreCase("Pushpa 2")
                    .stream().findFirst().orElse(null);
            Movie rrrForCampaign = movieRepository.findByTitleContainingIgnoreCase("RRR")
                    .stream().findFirst().orElse(null);

            if (studio != null) {
                Campaign c1 = new Campaign();
                c1.setTitle("Meet Allu Arjun at AMB Cinemas");
                c1.setDescription("Win a chance to meet the Pushpa star in person!");
                c1.setCampaignType(CampaignType.MEET_AND_GREET);
                c1.setPrizeDescription("In-person meet & greet with Allu Arjun at AMB Cinemas Hyderabad");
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
                        EntryActionType.ONE_CLICK_ENTER, EntryActionType.SHARE_WHATSAPP,
                        EntryActionType.SHARE_INSTAGRAM, EntryActionType.SHARE_TWITTER,
                        EntryActionType.REFER_FRIEND, EntryActionType.WRITE_REVIEW,
                        EntryActionType.SUBMIT_FAN_ART));

                Campaign c2 = new Campaign();
                c2.setTitle("Win Premiere Tickets for Pushpa 3");
                c2.setDescription("Be among the first to watch Pushpa 3! Win VIP premiere tickets.");
                c2.setCampaignType(CampaignType.PREMIERE_TICKETS);
                c2.setPrizeDescription("2 VIP premiere tickets per winner");
                c2.setImageUrl("https://m.media-amazon.com/images/M/MV5BNjgyYjI1YjgtYzY1My00MGVlLWI4NmEtYmRiZDZjNTliYjI4XkEyXkFqcGc@._V1_.jpg");
                c2.setCreatedBy(studio);
                c2.setMovie(pushpaForCampaign);
                c2.setWinnerSelectionMethod(WinnerSelectionMethod.RANDOM_DRAW);
                c2.setWinnerCount(10);
                c2.setStartDate(LocalDateTime.now().minusDays(2));
                c2.setEndDate(LocalDateTime.now().plusDays(14));
                c2.setStatus(CampaignStatus.ACTIVE);
                campaignService.createCampaign(c2, List.of(
                        EntryActionType.ONE_CLICK_ENTER, EntryActionType.SHARE_WHATSAPP,
                        EntryActionType.SHARE_TWITTER, EntryActionType.WATCH_TRAILER,
                        EntryActionType.DAILY_CHECK_IN, EntryActionType.SUBMIT_FAN_ART));

                Campaign c3 = new Campaign();
                c3.setTitle("RRR Signed Poster Giveaway");
                c3.setDescription("Win a poster signed by the entire cast of RRR!");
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
                        EntryActionType.ONE_CLICK_ENTER, EntryActionType.SHARE_WHATSAPP,
                        EntryActionType.WRITE_REVIEW, EntryActionType.COMPLETE_QUIZ));

                Campaign c4 = new Campaign();
                c4.setTitle("Exclusive Pushpa 3 Teaser Access");
                c4.setDescription("Be one of the first fans to see the Pushpa 3 teaser!");
                c4.setCampaignType(CampaignType.EARLY_TRAILER_ACCESS);
                c4.setPrizeDescription("Exclusive early access to the Pushpa 3 teaser trailer");
                c4.setCreatedBy(studio);
                c4.setMovie(pushpaForCampaign);
                c4.setWinnerSelectionMethod(WinnerSelectionMethod.RANDOM_DRAW);
                c4.setWinnerCount(50);
                c4.setStatus(CampaignStatus.DRAFT);
                campaignService.createCampaign(c4, List.of(
                        EntryActionType.ONE_CLICK_ENTER, EntryActionType.SHARE_INSTAGRAM));
            }
        }
    }

    private void seedFanRewards() {
        if (fanRewardRepository.count() == 0) {
            fanRewardRepository.save(new FanReward("Profile Highlight", "Get a highlighted border on your profile for 30 days", "fa-user-circle", 50, "PROFILE"));
            fanRewardRepository.save(new FanReward("Custom Badge", "Unlock an exclusive 'Early Adopter' badge", "fa-certificate", 100, "BADGE"));
            fanRewardRepository.save(new FanReward("Priority Access", "Get early access to new movie trailers for 7 days", "fa-bolt", 200, "EXCLUSIVE"));
            fanRewardRepository.save(new FanReward("VIP Flair", "Earn a gold VIP indicator next to your name", "fa-crown", 350, "PROFILE"));
            fanRewardRepository.save(new FanReward("Exclusive Wallpaper Pack", "Download exclusive MOPO movie wallpapers", "fa-images", 150, "EXCLUSIVE"));
            fanRewardRepository.save(new FanReward("Movie Quiz Master", "Unlock access to exclusive weekly trivia quizzes", "fa-question-circle", 250, "EXCLUSIVE"));
            fanRewardRepository.save(new FanReward("Hall of Fame", "Get permanently featured on the MOPO Hall of Fame page", "fa-star", 500, "VIP"));
            fanRewardRepository.save(new FanReward("Meet & Greet Entry", "One bonus entry into the next Meet & Greet campaign", "fa-ticket-alt", 750, "VIP"));
        }
    }

    private void seedCommunityContent() {
        if (moviePollRepository.count() == 0) {
            User studioUser = userRepository.findByEmail("studio@mopo.com").orElse(null);
            User fanUser = userRepository.findByEmail("fan@mopo.com").orElse(null);
            List<Movie> allMovies = movieRepository.findAll();

            if (studioUser != null && fanUser != null && !allMovies.isEmpty()) {
                Movie firstMovie = allMovies.get(0);
                Movie secondMovie = allMovies.size() > 1 ? allMovies.get(1) : firstMovie;
                Movie thirdMovie = allMovies.size() > 2 ? allMovies.get(2) : firstMovie;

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

                DiscussionThread disc1 = new DiscussionThread(fanUser,
                        "What made " + firstMovie.getTitle() + " a cultural phenomenon?",
                        "I've been thinking about why this movie connected with audiences on such a deep level.",
                        "DEBATE");
                disc1.setMovie(firstMovie);
                discussionThreadRepository.save(disc1);

                DiscussionThread disc2 = new DiscussionThread(fanUser,
                        "Underrated Indian films that deserve more recognition",
                        "Let's talk about films that didn't get the box office numbers they deserved but are genuinely brilliant.",
                        "GENERAL");
                discussionThreadRepository.save(disc2);

                DiscussionThread disc3 = new DiscussionThread(fanUser,
                        "The evolution of Indian action cinema",
                        "From classic Bollywood fight scenes to the global-scale VFX spectacles we see today.",
                        "REVIEW");
                disc3.setMovie(secondMovie);
                disc3.setIsPinned(true);
                discussionThreadRepository.save(disc3);

                DiscussionThread disc4 = new DiscussionThread(fanUser,
                        "Which upcoming sequel are you most excited for?",
                        "2025 and 2026 are packed with sequels. Which one are you counting down the days for?",
                        "QUESTION");
                discussionThreadRepository.save(disc4);

                FanTheory theory1 = new FanTheory(fanUser, firstMovie,
                        "The hidden meaning behind the title",
                        "I think the title isn't just a character name -- it's a metaphor for the entire struggle of the underclass in Indian society.",
                        false);
                fanTheoryRepository.save(theory1);

                FanTheory theory2 = new FanTheory(fanUser, secondMovie,
                        "Connection between the historical events and the film's timeline",
                        "After rewatching " + secondMovie.getTitle() + " multiple times, I noticed several deliberate parallels to real historical events.",
                        true);
                theory2.setLikeCount(12);
                fanTheoryRepository.save(theory2);

                FanTheory theory3 = new FanTheory(fanUser, thirdMovie,
                        "The sequel will reveal a major plot twist",
                        "Based on subtle clues planted throughout " + thirdMovie.getTitle() + ", I'm convinced the sequel will reveal a major twist.",
                        true);
                theory3.setLikeCount(7);
                fanTheoryRepository.save(theory3);

                BehindTheScenes bts1 = new BehindTheScenes(firstMovie, studioUser,
                        "Making of the climax sequence",
                        "Go behind the scenes of the jaw-dropping climax that took 45 days to shoot.",
                        "VIDEO", null, firstMovie.getPosterUrl(), true);
                behindTheScenesRepository.save(bts1);

                BehindTheScenes bts2 = new BehindTheScenes(secondMovie, studioUser,
                        "Director's commentary on the VFX work",
                        "The director reveals how the team created photorealistic visual effects on an Indian film budget.",
                        "INTERVIEW", null, secondMovie.getPosterUrl(), false);
                behindTheScenesRepository.save(bts2);

                BehindTheScenes bts3 = new BehindTheScenes(firstMovie, studioUser,
                        "Cast rehearsal footage",
                        "Rare rehearsal footage showing the lead actors preparing for their intense confrontation scenes.",
                        "VIDEO", null, firstMovie.getPosterUrl(), false);
                behindTheScenesRepository.save(bts3);

                BehindTheScenes bts4 = new BehindTheScenes(thirdMovie, studioUser,
                        "Costume design and art direction deep dive",
                        "An exclusive look at how the costume designer created over 200 unique outfits.",
                        "ARTICLE", null, thirdMovie.getPosterUrl(), true);
                behindTheScenesRepository.save(bts4);
            }
        }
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

    private void createRating(Movie movie, String source, double rating,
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
        movieRatingRepository.save(r);
    }

    private void seedCampaignAnalyticsDemoData() {
        if (campaignEntryRepository.count() > 0 || campaignRepository.count() == 0) return;

        log.info("Seeding campaign analytics demo data...");
        Random random = new Random(99);

        String[][] fanProfiles = {
            {"Ravi Kumar", "ravi@mopo.com", "Male", "Hyderabad", "Telangana", "1998-05-15"},
            {"Priya Sharma", "priya@mopo.com", "Female", "Mumbai", "Maharashtra", "2001-08-22"},
            {"Arjun Reddy", "arjun@mopo.com", "Male", "Hyderabad", "Telangana", "1995-03-10"},
            {"Sneha Patel", "sneha@mopo.com", "Female", "Bangalore", "Karnataka", "2000-11-30"},
            {"Karthik Nair", "karthik@mopo.com", "Male", "Chennai", "Tamil Nadu", "1997-07-18"},
            {"Ananya Rao", "ananya@mopo.com", "Female", "Hyderabad", "Telangana", "2003-01-25"},
            {"Vikram Singh", "vikram@mopo.com", "Male", "Delhi", "Delhi", "1993-12-05"},
            {"Divya Menon", "divya@mopo.com", "Female", "Bangalore", "Karnataka", "1999-09-14"},
            {"Rahul Verma", "rahul@mopo.com", "Male", "Mumbai", "Maharashtra", "2002-04-07"},
            {"Meera Krishnan", "meera@mopo.com", "Female", "Chennai", "Tamil Nadu", "1996-06-20"},
            {"Suresh Babu", "suresh@mopo.com", "Male", "Hyderabad", "Telangana", "1990-02-28"},
            {"Lakshmi Iyer", "lakshmi@mopo.com", "Female", "Mumbai", "Maharashtra", "2004-10-12"},
            {"Aditya Joshi", "aditya@mopo.com", "Male", "Pune", "Maharashtra", "1994-08-03"},
            {"Pooja Hegde", "poojah@mopo.com", "Female", "Hyderabad", "Telangana", "2001-05-19"},
            {"Naveen Chandra", "naveen@mopo.com", "Male", "Visakhapatnam", "Andhra Pradesh", "1998-11-08"},
            {"Swathi Reddy", "swathi@mopo.com", "Female", "Bangalore", "Karnataka", "2000-03-22"},
            {"Manoj Kumar", "manoj@mopo.com", "Male", "Jaipur", "Rajasthan", "1992-07-14"},
            {"Kavitha Devi", "kavitha@mopo.com", "Female", "Chennai", "Tamil Nadu", "1997-12-01"},
            {"Srinivas Rao", "srinivas@mopo.com", "Male", "Hyderabad", "Telangana", "1985-09-25"},
            {"Nithya Menen", "nithya@mopo.com", "Female", "Kochi", "Kerala", "1999-04-16"},
            {"Ajay Devgan", "ajay@mopo.com", "Male", "Kolkata", "West Bengal", "2001-01-30"},
            {"Ramya Krishna", "ramya@mopo.com", "Female", "Hyderabad", "Telangana", "1995-06-11"},
            {"Pavan Kalyan", "pavan@mopo.com", "Male", "Guntur", "Andhra Pradesh", "2003-08-05"},
            {"Samantha R", "samantha@mopo.com", "Female", "Chennai", "Tamil Nadu", "1998-02-17"},
            {"Ganesh B", "ganesh@mopo.com", "Male", "Bangalore", "Karnataka", "2000-10-29"},
        };

        for (String[] profile : fanProfiles) {
            if (!userRepository.existsByEmail(profile[1])) {
                User fan = new User(profile[0], profile[1], passwordEncoder.encode(demoPassword), UserRole.B2C_USER, null);
                fan.setGender(profile[2]);
                fan.setCity(profile[3]);
                fan.setState(profile[4]);
                fan.setDateOfBirth(LocalDate.parse(profile[5]));
                userRepository.save(fan);
            }
        }

        User demoFan = userRepository.findByEmail("fan@mopo.com").orElse(null);
        if (demoFan != null && demoFan.getCity() == null) {
            demoFan.setCity("Hyderabad");
            demoFan.setState("Telangana");
            demoFan.setGender("Male");
            demoFan.setDateOfBirth(LocalDate.of(2000, 3, 15));
            userRepository.save(demoFan);
        }

        List<Campaign> campaigns = campaignRepository.findAll();
        List<User> fans = userRepository.findAll().stream()
                .filter(u -> u.getRole() == UserRole.B2C_USER).toList();

        if (fans.isEmpty() || campaigns.isEmpty()) return;

        for (Campaign campaign : campaigns) {
            if (campaign.getStatus() == CampaignStatus.DRAFT) continue;

            int fanCount = Math.min(fans.size(), 8 + random.nextInt(Math.max(1, fans.size() - 7)));
            List<User> selectedFans = fans.subList(0, fanCount);

            for (User fan : selectedFans) {
                for (int v = 0; v < 1 + random.nextInt(3); v++) {
                    campaignAnalyticsService.recordView(campaign.getId(), fan);
                }

                CampaignEntry entry = new CampaignEntry(campaign, fan, EntryActionType.ONE_CLICK_ENTER,
                        EntryActionType.ONE_CLICK_ENTER.getDefaultEntries());
                entry.setEnteredAt(campaign.getStartDate() != null
                        ? campaign.getStartDate().plusHours(random.nextInt(240))
                        : LocalDateTime.now().minusDays(random.nextInt(10)));
                campaignEntryRepository.save(entry);

                if (random.nextDouble() < 0.65)
                    saveDemoEntry(campaign, fan, EntryActionType.SHARE_WHATSAPP, entry.getEnteredAt().plusMinutes(5 + random.nextInt(120)));
                if (random.nextDouble() < 0.40)
                    saveDemoEntry(campaign, fan, EntryActionType.SHARE_INSTAGRAM, entry.getEnteredAt().plusMinutes(10 + random.nextInt(180)));
                if (random.nextDouble() < 0.30)
                    saveDemoEntry(campaign, fan, EntryActionType.SHARE_TWITTER, entry.getEnteredAt().plusMinutes(15 + random.nextInt(240)));
                if (random.nextDouble() < 0.25)
                    saveDemoEntry(campaign, fan, EntryActionType.REFER_FRIEND, entry.getEnteredAt().plusMinutes(60 + random.nextInt(360)));
                if (random.nextDouble() < 0.35)
                    saveDemoEntry(campaign, fan, EntryActionType.WRITE_REVIEW, entry.getEnteredAt().plusMinutes(30 + random.nextInt(300)));
                if (random.nextDouble() < 0.45)
                    saveDemoEntry(campaign, fan, EntryActionType.WATCH_TRAILER, entry.getEnteredAt().plusMinutes(2 + random.nextInt(60)));
                if (random.nextDouble() < 0.20)
                    saveDemoEntry(campaign, fan, EntryActionType.DAILY_CHECK_IN, entry.getEnteredAt().plusDays(1));
            }

            int extraViewers = 5 + random.nextInt(10);
            for (int i = 0; i < extraViewers && i < fans.size(); i++) {
                campaignAnalyticsService.recordView(campaign.getId(), fans.get(fans.size() - 1 - (i % fans.size())));
            }
        }

        log.info("Campaign analytics demo data seeded successfully.");
    }

    private void saveDemoEntry(Campaign campaign, User fan, EntryActionType actionType, LocalDateTime enteredAt) {
        try {
            CampaignEntry e = new CampaignEntry(campaign, fan, actionType, actionType.getDefaultEntries());
            e.setEnteredAt(enteredAt);
            campaignEntryRepository.save(e);
        } catch (Exception ignored) {}
    }
}
