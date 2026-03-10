package com.mopo.service;

import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.*;
import java.util.stream.Collectors;

@Service
public class ValuationService {

    @Autowired
    private FilmMetadataRepository filmMetadataRepository;

    @Autowired
    private ValuationResultRepository valuationResultRepository;

    @Autowired
    private PlatformRateRepository platformRateRepository;

    @Autowired
    private MovieRepository movieRepository;


    /**
     * Calculate valuation for a film based on metadata
     */
    @Transactional
    public List<ValuationResult> calculateValuation(Long movieId, String genre, Integer runtimeMinutes, 
                                                     Integer releaseYear, String imdbId) {
        
        if (genre == null || genre.trim().isEmpty()) {
            throw new IllegalArgumentException("Genre is required");
        }
        if (runtimeMinutes == null || runtimeMinutes <= 0) {
            throw new IllegalArgumentException("Runtime must be a positive number");
        }
        
        // Get or create Movie entity
        Movie movie = movieRepository.findById(movieId).orElseGet(() -> {
            // Create a new movie if it doesn't exist
            Movie newMovie = new Movie();
            newMovie.setTitle("Film " + System.currentTimeMillis()); // Use timestamp to avoid conflicts
            newMovie.setGenre(genre);
            newMovie.setRuntimeMinutes(runtimeMinutes);
            if (releaseYear != null && releaseYear >= 1900 && releaseYear <= 2030) {
                newMovie.setReleaseDate(LocalDate.of(releaseYear, 1, 1));
            }
            return movieRepository.save(newMovie);
        });

        final Movie finalMovie = movie; // Make effectively final for lambda

        // Get or create FilmMetadata
        FilmMetadata metadata = filmMetadataRepository.findByMovie(finalMovie)
                .orElseGet(() -> {
                    FilmMetadata fm = new FilmMetadata();
                    fm.setMovie(finalMovie);
                    fm.setImdbId(imdbId);
                    // Generate mock scores
                    fm.setCastSocialReach(generateMockSocialReach());
                    fm.setVisualToneScore(generateMockVisualScore(genre));
                    fm.setLetterboxdActivityScore(generateMockLetterboxdScore());
                    fm.setGenreHeatScore(generateMockGenreHeat(genre));
                    return filmMetadataRepository.save(fm);
                });

        // Delete old valuations for this film
        valuationResultRepository.findByFilmMetadata(metadata)
                .forEach(valuationResultRepository::delete);

        // Calculate valuations for different platforms
        List<ValuationResult> results = new ArrayList<>();

        // AVOD Platforms (US)
        results.add(calculateAVODValuation(metadata, "Tubi", "US", genre, runtimeMinutes));
        results.add(calculateAVODValuation(metadata, "Pluto TV", "US", genre, runtimeMinutes));
        results.add(calculateAVODValuation(metadata, "The Roku Channel", "US", genre, runtimeMinutes));

        // SVOD Platforms
        results.add(calculateSVODValuation(metadata, "Amazon Prime", "DE", genre, runtimeMinutes));
        results.add(calculateSVODValuation(metadata, "Netflix", "UK", genre, runtimeMinutes));
        results.add(calculateSVODValuation(metadata, "Hulu", "US", genre, runtimeMinutes));

        // FAST Channel Suitability
        String fastSuitability = calculateFASTSuitability(genre);
        results.forEach(r -> r.setFastChannelSuitability(fastSuitability));

        // Save all results
        return results.stream()
                .map(valuationResultRepository::save)
                .collect(Collectors.toList());
    }

    /**
     * Calculate AVOD (Advertising Video On Demand) valuation
     */
    private ValuationResult calculateAVODValuation(FilmMetadata metadata, String platform, 
                                                   String territory, String genre, Integer runtime) {
        ValuationResult result = new ValuationResult();
        result.setFilmMetadata(metadata);
        result.setPlatform(platform);
        result.setValuationType("AVOD");
        result.setTerritory(territory);
        result.setCurrency("USD");
        result.setPeriod("per_year");

        // Get platform rate (or use mock data)
        PlatformRate rate = getOrCreatePlatformRate(platform, territory, genre, "CPM");
        BigDecimal cpm = rate.getRateValue();
        
        // Estimate views based on genre, runtime, and mock comparable data
        Long estimatedViews = estimateViews(genre, runtime, platform);
        result.setEstimatedViews(estimatedViews);

        // Calculate revenue: (Views / 1000) * CPM * Revenue Share * Ad Load Factor
        BigDecimal revenueShare = getRevenueShare(platform);
        BigDecimal adLoadFactor = getAdLoadFactor(platform);
        
        BigDecimal baseRevenue = BigDecimal.valueOf(estimatedViews)
                .divide(BigDecimal.valueOf(1000), 2, RoundingMode.HALF_UP)
                .multiply(cpm)
                .multiply(revenueShare)
                .multiply(adLoadFactor);

        // Apply genre multipliers
        BigDecimal genreMultiplier = getGenreMultiplier(genre, platform);
        BigDecimal adjustedRevenue = baseRevenue.multiply(genreMultiplier);

        // Set min/max with 20% variance
        BigDecimal variance = adjustedRevenue.multiply(BigDecimal.valueOf(0.2));
        result.setMinValue(adjustedRevenue.subtract(variance).max(BigDecimal.ZERO));
        result.setMaxValue(adjustedRevenue.add(variance));
        
        // Confidence score based on data availability
        result.setConfidenceScore(BigDecimal.valueOf(0.75)); // Mock: 75% confidence

        return result;
    }

    /**
     * Calculate SVOD (Subscription Video On Demand) valuation
     */
    private ValuationResult calculateSVODValuation(FilmMetadata metadata, String platform, 
                                                  String territory, String genre, Integer runtime) {
        ValuationResult result = new ValuationResult();
        result.setFilmMetadata(metadata);
        result.setPlatform(platform);
        result.setValuationType("SVOD");
        result.setTerritory(territory);
        result.setCurrency("USD");
        result.setPeriod("flat_fee");

        // Get flat fee rate (or use mock)
        PlatformRate rate = getOrCreatePlatformRate(platform, territory, genre, "FLAT_FEE");
        BigDecimal baseFee = rate.getRateValue();

        // Apply multipliers based on runtime and genre
        BigDecimal runtimeMultiplier = getRuntimeMultiplier(runtime);
        BigDecimal genreMultiplier = getGenreMultiplier(genre, platform);
        
        BigDecimal adjustedFee = baseFee
                .multiply(runtimeMultiplier)
                .multiply(genreMultiplier);

        // Set min/max with 15% variance
        BigDecimal variance = adjustedFee.multiply(BigDecimal.valueOf(0.15));
        result.setMinValue(adjustedFee.subtract(variance).max(BigDecimal.ZERO));
        result.setMaxValue(adjustedFee.add(variance));
        
        result.setConfidenceScore(BigDecimal.valueOf(0.70)); // Mock: 70% confidence

        return result;
    }

    /**
     * Get or create platform rate (with mock data)
     */
    private PlatformRate getOrCreatePlatformRate(String platform, String territory, 
                                                String genre, String rateType) {
        Optional<PlatformRate> existing = platformRateRepository
                .findByPlatformAndTerritoryAndGenreAndRateType(platform, territory, genre, rateType);
        
        if (existing.isPresent()) {
            return existing.get();
        }

        // Create mock rate
        PlatformRate rate = new PlatformRate();
        rate.setPlatform(platform);
        rate.setTerritory(territory);
        rate.setGenre(genre);
        rate.setRateType(rateType);
        rate.setSource("ESTIMATED");
        rate.setDataPoints(1);

        if ("CPM".equals(rateType)) {
            // Mock CPM rates (per 1000 views)
            rate.setRateValue(getMockCPM(platform));
        } else if ("FLAT_FEE".equals(rateType)) {
            // Mock flat fee rates
            rate.setRateValue(getMockFlatFee(platform, territory));
        }

        return platformRateRepository.save(rate);
    }

    /**
     * Mock CPM rates (in dollars per 1000 views)
     */
    private BigDecimal getMockCPM(String platform) {
        Map<String, BigDecimal> cpmRates = new HashMap<>();
        cpmRates.put("Tubi", BigDecimal.valueOf(6.00));
        cpmRates.put("Pluto TV", BigDecimal.valueOf(4.50));
        cpmRates.put("The Roku Channel", BigDecimal.valueOf(5.50));
        return cpmRates.getOrDefault(platform, BigDecimal.valueOf(5.00));
    }

    /**
     * Mock flat fee rates (in dollars)
     */
    private BigDecimal getMockFlatFee(String platform, String territory) {
        Map<String, BigDecimal> flatFees = new HashMap<>();
        flatFees.put("Amazon Prime_US", BigDecimal.valueOf(8000));
        flatFees.put("Amazon Prime_DE", BigDecimal.valueOf(15000));
        flatFees.put("Netflix_US", BigDecimal.valueOf(12000));
        flatFees.put("Netflix_UK", BigDecimal.valueOf(8000));
        flatFees.put("Hulu_US", BigDecimal.valueOf(6000));
        return flatFees.getOrDefault(platform + "_" + territory, BigDecimal.valueOf(10000));
    }

    /**
     * Estimate views based on genre and runtime (mock comparable data)
     */
    private Long estimateViews(String genre, Integer runtime, String platform) {
        // Base views by genre (mock data)
        Map<String, Long> genreBaseViews = new HashMap<>();
        genreBaseViews.put("Horror", 450000L);
        genreBaseViews.put("Thriller", 380000L);
        genreBaseViews.put("Action", 520000L);
        genreBaseViews.put("Comedy", 400000L);
        genreBaseViews.put("Drama", 300000L);
        genreBaseViews.put("Sci-Fi", 350000L);
        
        Long baseViews = genreBaseViews.getOrDefault(genre, 350000L);
        
        // Adjust for runtime (shorter films get more views)
        double runtimeFactor = runtime != null && runtime > 0 
                ? Math.max(0.7, 1.0 - (runtime - 90) * 0.002) 
                : 1.0;
        
        // Platform multiplier
        Map<String, Double> platformMultipliers = new HashMap<>();
        platformMultipliers.put("Tubi", 1.2);
        platformMultipliers.put("Pluto TV", 1.0);
        platformMultipliers.put("The Roku Channel", 0.9);
        
        double platformFactor = platformMultipliers.getOrDefault(platform, 1.0);
        
        return Math.round(baseViews * runtimeFactor * platformFactor);
    }

    /**
     * Get revenue share percentage
     */
    private BigDecimal getRevenueShare(String platform) {
        Map<String, BigDecimal> shares = new HashMap<>();
        shares.put("Tubi", BigDecimal.valueOf(0.50)); // 50%
        shares.put("Pluto TV", BigDecimal.valueOf(0.45)); // 45%
        shares.put("The Roku Channel", BigDecimal.valueOf(0.55)); // 55%
        return shares.getOrDefault(platform, BigDecimal.valueOf(0.50));
    }

    /**
     * Get ad load factor (percentage of ad inventory)
     */
    private BigDecimal getAdLoadFactor(String platform) {
        Map<String, BigDecimal> factors = new HashMap<>();
        factors.put("Tubi", BigDecimal.valueOf(0.85)); // 85% ad load
        factors.put("Pluto TV", BigDecimal.valueOf(0.80)); // 80% ad load
        factors.put("The Roku Channel", BigDecimal.valueOf(0.75)); // 75% ad load
        return factors.getOrDefault(platform, BigDecimal.valueOf(0.80));
    }

    /**
     * Get genre multiplier
     */
    private BigDecimal getGenreMultiplier(String genre, String platform) {
        // Horror/Thriller performs better on AVOD
        if (platform.contains("Tubi") || platform.contains("Pluto")) {
            if ("Horror".equalsIgnoreCase(genre) || "Thriller".equalsIgnoreCase(genre)) {
                return BigDecimal.valueOf(1.3);
            }
        }
        return BigDecimal.valueOf(1.0);
    }

    /**
     * Get runtime multiplier for SVOD
     */
    private BigDecimal getRuntimeMultiplier(Integer runtime) {
        if (runtime == null) return BigDecimal.ONE;
        if (runtime < 60) return BigDecimal.valueOf(0.7);
        if (runtime <= 90) return BigDecimal.ONE;
        if (runtime <= 120) return BigDecimal.valueOf(1.2);
        return BigDecimal.valueOf(1.1);
    }

    /**
     * Calculate FAST channel suitability
     */
    private String calculateFASTSuitability(String genre) {
        Set<String> highSuitability = Set.of("Horror", "Thriller", "Action", "Sci-Fi");
        Set<String> mediumSuitability = Set.of("Comedy", "Drama", "Crime");
        
        if (highSuitability.contains(genre)) {
            return "High";
        } else if (mediumSuitability.contains(genre)) {
            return "Medium";
        }
        return "Low";
    }

    /**
     * Generate mock social reach
     */
    private Integer generateMockSocialReach() {
        Random random = new Random();
        return 100000 + random.nextInt(900000); // 100k to 1M
    }

    /**
     * Generate mock visual tone score
     */
    private BigDecimal generateMockVisualScore(String genre) {
        Random random = new Random();
        // Horror/Thriller tend to have higher visual appeal scores
        double base = "Horror".equalsIgnoreCase(genre) || "Thriller".equalsIgnoreCase(genre) 
                ? 70.0 : 60.0;
        return BigDecimal.valueOf(base + random.nextDouble() * 20).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Generate mock Letterboxd activity score
     */
    private BigDecimal generateMockLetterboxdScore() {
        Random random = new Random();
        return BigDecimal.valueOf(40 + random.nextDouble() * 40).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Generate mock genre heat score
     */
    private BigDecimal generateMockGenreHeat(String genre) {
        Random random = new Random();
        // Horror is currently "hot"
        double base = "Horror".equalsIgnoreCase(genre) ? 75.0 : 55.0;
        return BigDecimal.valueOf(base + random.nextDouble() * 20).setScale(2, RoundingMode.HALF_UP);
    }

    /**
     * Get valuation results for a film
     */
    public List<ValuationResult> getValuations(Long movieId) {
        Movie movie = movieRepository.findById(movieId).orElse(null);
        if (movie == null) return Collections.emptyList();
        
        FilmMetadata metadata = filmMetadataRepository.findByMovie(movie).orElse(null);
        if (metadata == null) return Collections.emptyList();
        
        return valuationResultRepository.findByFilmMetadata(metadata);
    }
}

