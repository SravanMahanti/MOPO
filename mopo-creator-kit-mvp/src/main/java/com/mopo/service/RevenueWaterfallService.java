package com.mopo.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.entity.RevenueWaterfall;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.RevenueWaterfallRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/**
 * Revenue Waterfall Transparency Tracker
 *
 * Provides real-time visibility into how film revenue flows through
 * distributor fees, marketing costs, and talent participation to reach the producer.
 */
@Service
public class RevenueWaterfallService {

    private static final Logger log = LoggerFactory.getLogger(RevenueWaterfallService.class);

    private final RevenueWaterfallRepository repository;
    private final MovieRepository movieRepository;
    private final AiProviderService aiProviderService;
    private final ObjectMapper objectMapper;

    public RevenueWaterfallService(RevenueWaterfallRepository repository,
                                   MovieRepository movieRepository,
                                   AiProviderService aiProviderService,
                                   ObjectMapper objectMapper) {
        this.repository = repository;
        this.movieRepository = movieRepository;
        this.aiProviderService = aiProviderService;
        this.objectMapper = objectMapper;
    }

    /**
     * Calculate revenue waterfall based on input parameters
     */
    public WaterfallResult calculateWaterfall(Long movieId, WaterfallInput input) {
        log.info("Calculating revenue waterfall for movie {} with total revenue: {}",
                movieId, input.totalRevenue);

        WaterfallResult result = new WaterfallResult();
        result.tiers = new ArrayList<>();

        BigDecimal remaining = input.totalRevenue;
        BigDecimal cumulative = BigDecimal.ZERO;

        // Tier 1: Distributor Fee (typically largest)
        BigDecimal distributorAmount = input.totalRevenue
                .multiply(input.distributorFee.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);
        remaining = remaining.subtract(distributorAmount);
        cumulative = cumulative.add(distributorAmount);

        result.tiers.add(new WaterfallTier(
                "Distribution & Marketing",
                input.distributorFee,
                distributorAmount,
                cumulative,
                false
        ));

        // Tier 2: Sales Agent Fee
        BigDecimal salesAgentAmount = input.totalRevenue
                .multiply(input.salesAgentFee.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);
        remaining = remaining.subtract(salesAgentAmount);
        cumulative = cumulative.add(salesAgentAmount);

        result.tiers.add(new WaterfallTier(
                "Sales Agent Fee",
                input.salesAgentFee,
                salesAgentAmount,
                cumulative,
                false
        ));

        // Tier 3: Direct Production Budget Recovery
        BigDecimal budgetRecovery = input.productionBudget.min(remaining);
        remaining = remaining.subtract(budgetRecovery);
        cumulative = cumulative.add(budgetRecovery);

        BigDecimal budgetPercentage = input.totalRevenue.compareTo(BigDecimal.ZERO) > 0
                ? budgetRecovery.divide(input.totalRevenue, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                : BigDecimal.ZERO;

        result.tiers.add(new WaterfallTier(
                "Production Budget Recovery",
                budgetPercentage,
                budgetRecovery,
                cumulative,
                false
        ));

        // Tier 4: Marketing Spend Recovery
        BigDecimal marketingRecovery = input.marketingSpend.min(remaining);
        remaining = remaining.subtract(marketingRecovery);
        cumulative = cumulative.add(marketingRecovery);

        BigDecimal marketingPercentage = input.totalRevenue.compareTo(BigDecimal.ZERO) > 0
                ? marketingRecovery.divide(input.totalRevenue, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                : BigDecimal.ZERO;

        result.tiers.add(new WaterfallTier(
                "Marketing Recovery",
                marketingPercentage,
                marketingRecovery,
                cumulative,
                false
        ));

        // Tier 5: Investor Share
        BigDecimal investorAmount = remaining
                .multiply(input.investorShare.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);
        remaining = remaining.subtract(investorAmount);
        cumulative = cumulative.add(investorAmount);

        result.tiers.add(new WaterfallTier(
                "Investor Return",
                input.investorShare,
                investorAmount,
                cumulative,
                false
        ));

        // Tier 6: Talent Participation
        BigDecimal talentAmount = remaining
                .multiply(input.talentParticipation.divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP))
                .setScale(2, RoundingMode.HALF_UP);
        remaining = remaining.subtract(talentAmount);
        cumulative = cumulative.add(talentAmount);

        result.tiers.add(new WaterfallTier(
                "Talent Participation",
                input.talentParticipation,
                talentAmount,
                cumulative,
                false
        ));

        // Tier 7: Producer Net (what remains)
        result.tiers.add(new WaterfallTier(
                "Producer Net Profit",
                remaining.compareTo(BigDecimal.ZERO) > 0
                        ? remaining.divide(input.totalRevenue, 4, RoundingMode.HALF_UP)
                        .multiply(BigDecimal.valueOf(100))
                        : BigDecimal.ZERO,
                remaining,
                cumulative.add(remaining),
                true
        ));

        result.producerNet = remaining;

        // Calculate break-even point
        BigDecimal totalCosts = input.productionBudget.add(input.marketingSpend);
        result.breakEvenPoint = totalCosts.compareTo(BigDecimal.ZERO) > 0
                ? totalCosts
                        .divide(BigDecimal.ONE.subtract(
                                input.distributorFee.add(input.salesAgentFee)
                                        .divide(BigDecimal.valueOf(100), 4, RoundingMode.HALF_UP)),
                                2, RoundingMode.HALF_UP)
                : BigDecimal.ZERO;

        // Calculate ROI
        if (input.productionBudget.compareTo(BigDecimal.ZERO) > 0) {
            result.roi = remaining
                    .divide(input.productionBudget, 4, RoundingMode.HALF_UP)
                    .multiply(BigDecimal.valueOf(100));
        } else {
            result.roi = BigDecimal.ZERO;
        }

        // Get AI analysis
        result.aiInsight = analyzeDealFairness(result);

        return result;
    }

    /**
     * Analyze deal fairness using AI
     */
    public String analyzeDealFairness(WaterfallResult result) {
        try {
            String systemPrompt = """
                    You are a film industry expert analyzing revenue waterfall structures.
                    Evaluate the fairness of this deal structure for indie producers.
                    Consider:
                    - Industry standard distributor fees (15-30% for indie, 25-50% for studios)
                    - Producer's net percentage (should typically be 10-30%)
                    - Investor ROI fairness
                    - Risk distribution

                    Provide 2-3 sentences on deal fairness and red flags if any.
                    """;

            StringBuilder tiersSummary = new StringBuilder();
            for (WaterfallTier tier : result.tiers) {
                tiersSummary.append(String.format("- %s: %.2f%% ($%.2f)\n",
                        tier.name, tier.percentage, tier.amount));
            }

            String userMessage = String.format("""
                    Revenue Waterfall Analysis:
                    Total Revenue: $%.2f
                    Producer Net: $%.2f (%.2f%%)
                    ROI: %.2f%%

                    Tiers:
                    %s

                    Analyze this deal structure for fairness.
                    """,
                    result.tiers.stream()
                            .filter(t -> "Distribution & Marketing".equals(t.name))
                            .findFirst()
                            .map(t -> BigDecimal.ZERO)
                            .orElse(BigDecimal.ZERO),
                    result.producerNet,
                    result.producerNet.divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_UP),
                    result.roi,
                    tiersSummary);

            Optional<String> response = aiProviderService.sendMessage(systemPrompt, userMessage);
            return response.orElse("Unable to generate AI insight at this time.");
        } catch (Exception e) {
            log.error("Error generating AI fairness analysis: {}", e.getMessage());
            return "Unable to generate AI insight due to service error.";
        }
    }

    /**
     * Save waterfall analysis
     */
    public RevenueWaterfall saveWaterfall(Long movieId, Long userId, WaterfallResult result,
                                          WaterfallInput input) {
        try {
            RevenueWaterfall waterfall = new RevenueWaterfall(movieId, userId, input.totalRevenue);
            waterfall.setProducerNet(result.producerNet);
            waterfall.setRoi(result.roi);
            waterfall.setAiInsight(result.aiInsight);
            waterfall.setWaterfallJson(objectMapper.writeValueAsString(result));

            return repository.save(waterfall);
        } catch (Exception e) {
            log.error("Error saving waterfall: {}", e.getMessage());
            throw new RuntimeException("Failed to save waterfall analysis", e);
        }
    }

    /**
     * Get saved waterfalls for a movie
     */
    public List<RevenueWaterfall> getWaterfallsByMovie(Long movieId) {
        return repository.findByMovieIdOrderByCreatedAtDesc(movieId);
    }

    /**
     * Get saved waterfalls for a user
     */
    public List<RevenueWaterfall> getWaterfallsByUser(Long userId) {
        return repository.findByUserIdOrderByCreatedAtDesc(userId);
    }

    // DTOs
    public static class WaterfallInput {
        public BigDecimal totalRevenue;
        public BigDecimal distributorFee;
        public BigDecimal salesAgentFee;
        public BigDecimal productionBudget;
        public BigDecimal marketingSpend;
        public BigDecimal investorShare;
        public BigDecimal talentParticipation;

        public WaterfallInput() {
        }

        public WaterfallInput(BigDecimal totalRevenue, BigDecimal distributorFee,
                            BigDecimal salesAgentFee, BigDecimal productionBudget,
                            BigDecimal marketingSpend, BigDecimal investorShare,
                            BigDecimal talentParticipation) {
            this.totalRevenue = totalRevenue;
            this.distributorFee = distributorFee;
            this.salesAgentFee = salesAgentFee;
            this.productionBudget = productionBudget;
            this.marketingSpend = marketingSpend;
            this.investorShare = investorShare;
            this.talentParticipation = talentParticipation;
        }
    }

    public static class WaterfallResult {
        public List<WaterfallTier> tiers;
        public BigDecimal producerNet;
        public BigDecimal breakEvenPoint;
        public BigDecimal roi;
        public String aiInsight;

        public WaterfallResult() {
        }
    }

    public static class WaterfallTier {
        public String name;
        public BigDecimal percentage;
        public BigDecimal amount;
        public BigDecimal cumulative;
        public boolean isProducerTier;

        public WaterfallTier() {
        }

        public WaterfallTier(String name, BigDecimal percentage, BigDecimal amount,
                            BigDecimal cumulative, boolean isProducerTier) {
            this.name = name;
            this.percentage = percentage;
            this.amount = amount;
            this.cumulative = cumulative;
            this.isProducerTier = isProducerTier;
        }
    }
}
