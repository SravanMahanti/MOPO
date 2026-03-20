package com.mopo.service;

import com.mopo.config.ClaudeConfig;
import com.mopo.entity.*;
import com.mopo.repository.DealOfferRepository;
import com.mopo.repository.RoyaltyStatementRepository;
import com.mopo.repository.ValuationResultRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
public class AiValuationService {

    private static final Logger log = LoggerFactory.getLogger(AiValuationService.class);

    private static final String SYSTEM_PROMPT = """
            You are MOPO's AI Film Deal Analyst — an expert in independent film distribution, \
            streaming platform economics, and deal negotiation. You help independent filmmakers \
            and producers understand the true value of their content and negotiate better deals.

            Your knowledge includes:
            - AVOD (advertising-based) platform economics: CPMs, ad fill rates, revenue shares
            - SVOD (subscription-based) flat-fee licensing: typical ranges by genre, territory, runtime
            - FAST channel suitability and monetization
            - Genre performance trends on streaming platforms (horror/thriller outperform on AVOD, etc.)
            - Territory-specific market dynamics (US, UK, DE, etc.)
            - Deal term structures and their impact on total value
            - Common negotiation tactics and counter-offer strategies

            Guidelines:
            - Be direct, specific, and actionable. Producers need clear advice, not hedging.
            - Use concrete numbers and percentages when comparing deals.
            - Always suggest a specific counter-offer amount and strategy when a deal is below market.
            - Reference comparable deal patterns to justify your analysis.
            - Format your response in clear sections with headers.
            - Keep your analysis concise but thorough — aim for 200-400 words.
            """;

    @Autowired
    private AiProviderService aiProviderService;

    @Autowired
    private ClaudeConfig claudeConfig;

    @Autowired
    private ValuationResultRepository valuationResultRepository;

    @Autowired
    private DealOfferRepository dealOfferRepository;

    @Autowired
    private RoyaltyStatementRepository royaltyStatementRepository;

    /**
     * Generate AI-powered analysis for a deal offer.
     * Falls back to a rule-based summary when Claude is unavailable.
     */
    public String analyzeDeal(DealOffer deal, List<ValuationResult> valuations,
                              String genre, Integer runtimeMinutes, Integer releaseYear) {

        String prompt = buildDealAnalysisPrompt(deal, valuations, genre, runtimeMinutes, releaseYear);

        Optional<String> aiResponse = aiProviderService.sendMessage(SYSTEM_PROMPT, prompt);

        return aiResponse.orElseGet(() -> generateFallbackAnalysis(deal, valuations, genre));
    }

    /**
     * Generate AI-powered valuation summary after platform calculations.
     * Falls back to a rule-based summary when Claude is unavailable.
     */
    public String generateValuationSummary(List<ValuationResult> valuations,
                                           String genre, Integer runtimeMinutes, Integer releaseYear) {

        String prompt = buildValuationSummaryPrompt(valuations, genre, runtimeMinutes, releaseYear);

        Optional<String> aiResponse = aiProviderService.sendMessage(SYSTEM_PROMPT, prompt);

        return aiResponse.orElseGet(() -> generateFallbackValuationSummary(valuations, genre));
    }

    public boolean isAiEnabled() {
        return aiProviderService.isAnyProviderConfigured();
    }

    // --- Prompt builders ---

    private String buildDealAnalysisPrompt(DealOffer deal, List<ValuationResult> valuations,
                                           String genre, Integer runtimeMinutes, Integer releaseYear) {

        StringBuilder sb = new StringBuilder();
        sb.append("Analyze this distribution deal offer for an independent film:\n\n");

        sb.append("## Deal Details\n");
        sb.append("- Platform: ").append(deal.getPlatform()).append("\n");
        sb.append("- Offer Amount: $").append(deal.getOfferAmount().setScale(0, RoundingMode.HALF_UP)).append("\n");
        sb.append("- Term: ").append(deal.getTermYears()).append(" year(s)\n");
        sb.append("- Territory: ").append(deal.getTerritory()).append("\n");

        sb.append("\n## Film Details\n");
        sb.append("- Genre: ").append(genre != null ? genre : "Unknown").append("\n");
        if (runtimeMinutes != null) {
            sb.append("- Runtime: ").append(runtimeMinutes).append(" minutes\n");
        }
        if (releaseYear != null) {
            sb.append("- Release Year: ").append(releaseYear).append("\n");
        }

        if (deal.getDealGrade() != null) {
            sb.append("\n## MOPO's Automated Grading\n");
            sb.append("- Grade: ").append(deal.getDealGrade()).append("\n");
            if (deal.getMarketVariancePercent() != null) {
                sb.append("- Market Variance: ").append(deal.getMarketVariancePercent().setScale(1, RoundingMode.HALF_UP)).append("%\n");
            }
            if (deal.getMarketValueMin() != null && deal.getMarketValueMax() != null) {
                sb.append("- Estimated Market Range: $")
                        .append(deal.getMarketValueMin().setScale(0, RoundingMode.HALF_UP))
                        .append(" - $")
                        .append(deal.getMarketValueMax().setScale(0, RoundingMode.HALF_UP))
                        .append("\n");
            }
        }

        if (valuations != null && !valuations.isEmpty()) {
            sb.append("\n## Platform Valuations (MOPO Estimates)\n");
            for (ValuationResult v : valuations) {
                sb.append("- ").append(v.getPlatform()).append(" (").append(v.getValuationType()).append(", ")
                        .append(v.getTerritory()).append("): $")
                        .append(v.getMinValue().setScale(0, RoundingMode.HALF_UP))
                        .append(" - $")
                        .append(v.getMaxValue().setScale(0, RoundingMode.HALF_UP));
                if (v.getEstimatedViews() != null) {
                    sb.append(" | Est. ").append(String.format("%,d", v.getEstimatedViews())).append(" views");
                }
                sb.append("\n");
            }
        }

        appendHistoricalContext(sb, deal.getPlatform(), deal.getTerritory());

        sb.append("\n## Your Task\n");
        sb.append("1. Assess whether this deal is fair, and explain why with specific reasoning.\n");
        sb.append("2. If below market, suggest a specific counter-offer amount and negotiation strategy.\n");
        sb.append("3. Highlight any red flags or opportunities in the deal terms.\n");
        sb.append("4. Give one concrete action the producer should take next.\n");

        return sb.toString();
    }

    private String buildValuationSummaryPrompt(List<ValuationResult> valuations,
                                               String genre, Integer runtimeMinutes, Integer releaseYear) {

        StringBuilder sb = new StringBuilder();
        sb.append("Summarize the distribution valuation for this independent film:\n\n");

        sb.append("## Film Details\n");
        sb.append("- Genre: ").append(genre != null ? genre : "Unknown").append("\n");
        if (runtimeMinutes != null) {
            sb.append("- Runtime: ").append(runtimeMinutes).append(" minutes\n");
        }
        if (releaseYear != null) {
            sb.append("- Release Year: ").append(releaseYear).append("\n");
        }

        if (valuations != null && !valuations.isEmpty()) {
            sb.append("\n## Platform Valuations\n");
            for (ValuationResult v : valuations) {
                sb.append("- ").append(v.getPlatform()).append(" (").append(v.getValuationType()).append(", ")
                        .append(v.getTerritory()).append("): $")
                        .append(v.getMinValue().setScale(0, RoundingMode.HALF_UP))
                        .append(" - $")
                        .append(v.getMaxValue().setScale(0, RoundingMode.HALF_UP));
                if ("per_year".equals(v.getPeriod())) {
                    sb.append("/year");
                } else {
                    sb.append(" flat fee");
                }
                sb.append("\n");
            }

            String fastSuitability = valuations.get(0).getFastChannelSuitability();
            if (fastSuitability != null) {
                sb.append("- FAST Channel Suitability: ").append(fastSuitability).append("\n");
            }
        }

        sb.append("\n## Your Task\n");
        sb.append("1. Provide a 2-3 sentence executive summary of the film's distribution value.\n");
        sb.append("2. Identify the highest-value platform opportunity and explain why.\n");
        sb.append("3. Suggest a distribution strategy (which platforms to prioritize and why).\n");
        sb.append("4. Note any genre-specific trends that affect this valuation.\n");

        return sb.toString();
    }

    private void appendHistoricalContext(StringBuilder sb, String platform, String territory) {
        List<RoyaltyStatement> statements = royaltyStatementRepository.findByPlatform(platform);
        List<RoyaltyStatement> processed = statements.stream()
                .filter(s -> "PROCESSED".equals(s.getStatus()))
                .collect(Collectors.toList());

        if (!processed.isEmpty()) {
            sb.append("\n## Historical Royalty Data (Anonymized, from MOPO Database)\n");
            for (RoyaltyStatement rs : processed) {
                sb.append("- Period: ").append(rs.getStatementPeriodStart()).append(" to ").append(rs.getStatementPeriodEnd());
                if (rs.getRevenueAmount() != null) {
                    sb.append(" | Revenue: $").append(rs.getRevenueAmount().setScale(0, RoundingMode.HALF_UP));
                }
                if (rs.getViewsCount() != null) {
                    sb.append(" | Views: ").append(String.format("%,d", rs.getViewsCount()));
                }
                if (rs.getCpm() != null) {
                    sb.append(" | Effective CPM: $").append(rs.getCpm().setScale(2, RoundingMode.HALF_UP));
                }
                sb.append("\n");
            }
        }

        List<DealOffer> pastDeals = dealOfferRepository.findAll().stream()
                .filter(d -> platform.equals(d.getPlatform()) && d.getDealGrade() != null)
                .limit(5)
                .collect(Collectors.toList());

        if (!pastDeals.isEmpty()) {
            sb.append("\n## Comparable Deals in MOPO Database\n");
            for (DealOffer pd : pastDeals) {
                sb.append("- ").append(pd.getPlatform()).append(" | $")
                        .append(pd.getOfferAmount().setScale(0, RoundingMode.HALF_UP))
                        .append(" / ").append(pd.getTermYears()).append("yr")
                        .append(" | ").append(pd.getTerritory())
                        .append(" | Grade: ").append(pd.getDealGrade())
                        .append("\n");
            }
        }
    }

    // --- Fallback rule-based analysis (when Claude is unavailable) ---

    private String generateFallbackAnalysis(DealOffer deal, List<ValuationResult> valuations, String genre) {
        StringBuilder sb = new StringBuilder();

        sb.append("## Deal Assessment\n\n");

        String grade = deal.getDealGrade();
        BigDecimal variance = deal.getMarketVariancePercent();

        if ("EXCELLENT".equals(grade) || "GOOD".equals(grade)) {
            sb.append("**Verdict: This is a ").append(grade.toLowerCase()).append(" deal.** ");
            sb.append("The offer of $").append(deal.getOfferAmount().setScale(0, RoundingMode.HALF_UP));
            sb.append(" is ").append(variance != null ? variance.abs().setScale(1, RoundingMode.HALF_UP) + "%" : "");
            sb.append(" above our market estimate. ");
            sb.append("For a ").append(deal.getTermYears()).append("-year ").append(deal.getPlatform());
            sb.append(" deal in ").append(deal.getTerritory()).append(", this is competitive.\n\n");
            sb.append("**Recommendation:** Consider accepting, but negotiate for performance bonuses ");
            sb.append("or a shorter exclusivity window to retain flexibility.\n");
        } else if ("FAIR".equals(grade)) {
            sb.append("**Verdict: This is a fair deal, close to market rate.** ");
            sb.append("The $").append(deal.getOfferAmount().setScale(0, RoundingMode.HALF_UP));
            sb.append(" offer is within 5% of our estimated market range ($");
            if (deal.getMarketValueMin() != null && deal.getMarketValueMax() != null) {
                sb.append(deal.getMarketValueMin().setScale(0, RoundingMode.HALF_UP));
                sb.append(" - $").append(deal.getMarketValueMax().setScale(0, RoundingMode.HALF_UP));
            }
            sb.append(").\n\n");
            sb.append("**Recommendation:** There is room to negotiate 10-15% higher. ");
            sb.append("Counter at $").append(
                    deal.getOfferAmount().multiply(BigDecimal.valueOf(1.15)).setScale(0, RoundingMode.HALF_UP)
            ).append(" and cite comparable ").append(genre != null ? genre.toLowerCase() : "").append(" titles on the platform.\n");
        } else {
            sb.append("**Verdict: This deal is below market rate.** ");
            sb.append("At $").append(deal.getOfferAmount().setScale(0, RoundingMode.HALF_UP));
            sb.append(", the offer is ");
            sb.append(variance != null ? variance.abs().setScale(1, RoundingMode.HALF_UP) + "%" : "significantly");
            sb.append(" below our estimated market value.\n\n");

            BigDecimal suggestedCounter = deal.getMarketValueMin() != null
                    ? deal.getMarketValueMin().add(deal.getMarketValueMax()).divide(BigDecimal.valueOf(2), 0, RoundingMode.HALF_UP)
                    : deal.getOfferAmount().multiply(BigDecimal.valueOf(1.30)).setScale(0, RoundingMode.HALF_UP);

            sb.append("**Counter-Offer Strategy:**\n");
            sb.append("- Counter at **$").append(suggestedCounter).append("** (market midpoint)\n");
            sb.append("- Emphasize ").append(genre != null ? genre.toLowerCase() + " " : "");
            sb.append("content performance on ").append(deal.getPlatform()).append("\n");
            sb.append("- If they won't move on price, negotiate for a shorter term (");
            sb.append(Math.max(1, deal.getTermYears() - 1)).append(" year");
            sb.append(deal.getTermYears() > 2 ? "s" : "").append(") ");
            sb.append("or non-exclusive rights to maximize total revenue across platforms\n");
        }

        if (!claudeConfig.isConfigured()) {
            sb.append("\n---\n*Enable the Claude API for deeper AI-powered analysis ");
            sb.append("with comparable deal data, negotiation scripts, and market trend insights.*\n");
        }

        return sb.toString();
    }

    private String generateFallbackValuationSummary(List<ValuationResult> valuations, String genre) {
        if (valuations == null || valuations.isEmpty()) {
            return "No valuation data available. Please calculate a valuation first.";
        }

        StringBuilder sb = new StringBuilder();
        sb.append("## Distribution Value Summary\n\n");

        BigDecimal totalMinAVOD = BigDecimal.ZERO;
        BigDecimal totalMaxAVOD = BigDecimal.ZERO;
        BigDecimal totalMinSVOD = BigDecimal.ZERO;
        BigDecimal totalMaxSVOD = BigDecimal.ZERO;
        String bestPlatform = "";
        BigDecimal bestValue = BigDecimal.ZERO;

        for (ValuationResult v : valuations) {
            BigDecimal midpoint = v.getMinValue().add(v.getMaxValue())
                    .divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
            if (midpoint.compareTo(bestValue) > 0) {
                bestValue = midpoint;
                bestPlatform = v.getPlatform() + " (" + v.getTerritory() + ")";
            }
            if ("AVOD".equals(v.getValuationType())) {
                totalMinAVOD = totalMinAVOD.add(v.getMinValue());
                totalMaxAVOD = totalMaxAVOD.add(v.getMaxValue());
            } else {
                totalMinSVOD = totalMinSVOD.add(v.getMinValue());
                totalMaxSVOD = totalMaxSVOD.add(v.getMaxValue());
            }
        }

        sb.append("Your ").append(genre != null ? genre.toLowerCase() + " " : "");
        sb.append("film has a combined estimated value of **$");
        BigDecimal totalMin = totalMinAVOD.add(totalMinSVOD);
        BigDecimal totalMax = totalMaxAVOD.add(totalMaxSVOD);
        sb.append(totalMin.setScale(0, RoundingMode.HALF_UP));
        sb.append(" - $").append(totalMax.setScale(0, RoundingMode.HALF_UP));
        sb.append("** across all analyzed platforms.\n\n");

        sb.append("**Highest-value opportunity:** ").append(bestPlatform);
        sb.append(" at ~$").append(bestValue.setScale(0, RoundingMode.HALF_UP)).append("\n\n");

        sb.append("**Strategy:** ");
        if ("Horror".equalsIgnoreCase(genre) || "Thriller".equalsIgnoreCase(genre)) {
            sb.append("Horror/thriller content performs exceptionally well on AVOD platforms like Tubi ");
            sb.append("due to high CPMs in the genre. Prioritize AVOD licensing for recurring revenue, ");
            sb.append("then negotiate SVOD flat fees for additional territories.");
        } else if ("Action".equalsIgnoreCase(genre)) {
            sb.append("Action films have broad appeal across both AVOD and SVOD. ");
            sb.append("Secure a strong SVOD flat fee first, then layer in AVOD deals for non-exclusive territories.");
        } else {
            sb.append("Consider a windowed approach: secure the highest flat-fee SVOD deal first, ");
            sb.append("then move to AVOD after the exclusivity period for ongoing revenue.");
        }

        if (!claudeConfig.isConfigured()) {
            sb.append("\n\n---\n*Enable the Claude API for AI-powered insights ");
            sb.append("with market trend analysis and personalized distribution strategy.*\n");
        }

        return sb.toString();
    }
}
