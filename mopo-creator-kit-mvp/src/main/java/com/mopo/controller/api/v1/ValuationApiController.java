package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.*;
import com.mopo.repository.DealOfferRepository;
import com.mopo.repository.FilmMetadataRepository;
import com.mopo.repository.UserRepository;
import com.mopo.repository.ValuationResultRepository;
import com.mopo.service.AiUsageMeteringService;
import com.mopo.service.AiValuationService;
import com.mopo.service.DealGraderService;
import com.mopo.service.TierGateService;
import com.mopo.service.ValuationService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1/valuation")
@Tag(name = "Valuation", description = "Film valuation and deal grading")
public class ValuationApiController {

    private final ValuationService valuationService;
    private final AiValuationService aiValuationService;
    private final DealGraderService dealGraderService;
    private final TierGateService tierGateService;
    private final AiUsageMeteringService meteringService;
    private final UserRepository userRepository;
    private final FilmMetadataRepository filmMetadataRepository;
    private final DealOfferRepository dealOfferRepository;
    private final ValuationResultRepository valuationResultRepository;

    public ValuationApiController(ValuationService valuationService,
                                  AiValuationService aiValuationService,
                                  DealGraderService dealGraderService,
                                  TierGateService tierGateService,
                                  AiUsageMeteringService meteringService,
                                  UserRepository userRepository,
                                  FilmMetadataRepository filmMetadataRepository,
                                  DealOfferRepository dealOfferRepository,
                                  ValuationResultRepository valuationResultRepository) {
        this.valuationService = valuationService;
        this.aiValuationService = aiValuationService;
        this.dealGraderService = dealGraderService;
        this.tierGateService = tierGateService;
        this.meteringService = meteringService;
        this.userRepository = userRepository;
        this.filmMetadataRepository = filmMetadataRepository;
        this.dealOfferRepository = dealOfferRepository;
        this.valuationResultRepository = valuationResultRepository;
    }

    @PostMapping("/calculate")
    @Operation(summary = "Calculate valuation for a movie")
    public ResponseEntity<ApiResponse<ValuationResponseData>> calculateValuation(
            Authentication authentication,
            @RequestBody CalculateValuationRequest request) {
        // PRO-only (plan flag ai_valuation): must run before the try block —
        // the catch below would turn the gate's 402 into a 500.
        tierGateService.requireAiValuation(authentication);
        // Metered: the monthly AI cap (429) is also checked before the try
        // block, for the same reason. The tier gate above already resolved
        // the user, so this lookup cannot fail for a gated caller.
        User meteredUser = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (meteredUser == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
        }
        meteringService.requireAllowance(meteredUser, AiFeature.VALUATION_CALCULATION);
        if (request == null || request.getGenre() == null || request.getGenre().isBlank()
                || request.getRuntimeMinutes() == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("genre and runtimeMinutes are required"));
        }
        try {
            Long movieId = request.getMovieId() == null ? 1L : request.getMovieId();

            List<ValuationResult> results = valuationService.calculateValuation(
                    movieId, request.getGenre(), request.getRuntimeMinutes(),
                    request.getReleaseYear(), request.getImdbId());

            List<ValuationResultDto> resultDtos = results.stream()
                    .map(ValuationResultDto::from)
                    .collect(Collectors.toList());

            String aiSummary = aiValuationService.generateValuationSummary(
                    results, request.getGenre(), request.getRuntimeMinutes(), request.getReleaseYear());

            // Record only when a real provider served the summary; the
            // rule-based fallback (no provider configured) costs nothing.
            if (aiValuationService.isAiEnabled()) {
                meteringService.recordUsage(meteredUser, AiFeature.VALUATION_CALCULATION);
            }

            ValuationResponseData data = new ValuationResponseData();
            data.setResults(resultDtos);
            data.setAiSummary(aiSummary);
            data.setAiEnabled(aiValuationService.isAiEnabled());

            return ResponseEntity.ok(ApiResponse.ok(data, "Valuation calculated successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Valuation failed: " + e.getMessage()));
        }
    }

    @GetMapping("/results")
    @Operation(summary = "Get existing valuation results for a movie")
    public ResponseEntity<ApiResponse<List<ValuationResultDto>>> getResults(@RequestParam Long movieId) {
        try {
            List<ValuationResult> results = valuationService.getValuations(movieId);
            List<ValuationResultDto> dtos = results.stream()
                    .map(ValuationResultDto::from)
                    .collect(Collectors.toList());
            return ResponseEntity.ok(ApiResponse.ok(dtos));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to retrieve results: " + e.getMessage()));
        }
    }

    @GetMapping("/history")
    @Operation(summary = "Get current user's valuation history")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getValuationHistory(
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }

            List<DealOffer> deals = dealOfferRepository.findByUserOrderByCreatedAtDesc(user);
            List<Map<String, Object>> history = deals.stream().map(deal -> {
                Map<String, Object> item = new HashMap<>();
                item.put("dealId", deal.getId());
                item.put("dealGrade", deal.getDealGrade());
                item.put("platform", deal.getPlatform());
                item.put("offerAmount", deal.getOfferAmount());
                item.put("territory", deal.getTerritory());
                item.put("createdAt", deal.getCreatedAt());
                return item;
            }).collect(Collectors.toList());

            return ResponseEntity.ok(ApiResponse.ok(history));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to retrieve history: " + e.getMessage()));
        }
    }

    @PostMapping("/grade-deal")
    @Operation(summary = "Grade a deal offer with AI analysis")
    public ResponseEntity<ApiResponse<DealGradeResponseData>> gradeDeal(
            Authentication authentication,
            @RequestBody GradeDealRequest request) {
        // PRO-only (plan flag ai_valuation): must run before the try block —
        // the catch below would turn the gate's 402 into a 500.
        tierGateService.requireAiValuation(authentication);
        // Metered (429), also before the try block, same reason as above.
        User meteredUser = userRepository.findByEmail(authentication.getName()).orElse(null);
        if (meteredUser == null) {
            return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
        }
        meteringService.requireAllowance(meteredUser, AiFeature.DEAL_GRADING);
        if (request == null || request.getFilmMetadataId() == null || request.getPlatform() == null
                || request.getOfferAmount() == null || request.getTermYears() == null
                || request.getTerritory() == null) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("filmMetadataId, platform, offerAmount, termYears and territory are required"));
        }
        try {
            User user = meteredUser;

            FilmMetadata metadata = filmMetadataRepository.findById(request.getFilmMetadataId()).orElse(null);
            if (metadata == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Film metadata not found"));
            }

            DealOffer deal = dealGraderService.gradeDeal(user, metadata, request.getPlatform(),
                    request.getOfferAmount(), request.getTermYears(), request.getTerritory());

            String description = dealGraderService.getGradeDescription(deal.getDealGrade());
            String color = dealGraderService.getGradeColor(deal.getDealGrade());

            List<ValuationResult> valuations = valuationResultRepository.findByFilmMetadata(metadata);

            String genre = metadata.getMovie() != null ? metadata.getMovie().getGenre() : null;
            Integer runtime = metadata.getMovie() != null ? metadata.getMovie().getRuntimeMinutes() : null;
            Integer releaseYr = metadata.getMovie() != null && metadata.getMovie().getReleaseDate() != null
                    ? metadata.getMovie().getReleaseDate().getYear() : null;

            String aiInsights = aiValuationService.analyzeDeal(deal, valuations, genre, runtime, releaseYr);
            deal.setAiInsights(aiInsights);
            dealOfferRepository.save(deal);

            // Record only when a real provider served the analysis; the
            // rule-based fallback (no provider configured) costs nothing.
            if (aiValuationService.isAiEnabled()) {
                meteringService.recordUsage(meteredUser, AiFeature.DEAL_GRADING);
            }

            DealGradeResponseData data = new DealGradeResponseData();
            data.setDealId(deal.getId());
            data.setDealGrade(deal.getDealGrade());
            data.setGradeDescription(description);
            data.setGradeColor(color);
            data.setAiInsights(aiInsights);
            data.setAiEnabled(aiValuationService.isAiEnabled());

            return ResponseEntity.ok(ApiResponse.ok(data, "Deal graded successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Deal grading failed: " + e.getMessage()));
        }
    }

    @GetMapping("/deals")
    @Operation(summary = "Get current user's deal history")
    public ResponseEntity<ApiResponse<List<DealOffer>>> getUserDeals(Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }
            List<DealOffer> deals = dealOfferRepository.findByUserOrderByCreatedAtDesc(user);
            return ResponseEntity.ok(ApiResponse.ok(deals));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Failed to retrieve deals: " + e.getMessage()));
        }
    }

    @PostMapping("/royalty/upload")
    @Operation(summary = "Upload a royalty statement PDF")
    public ResponseEntity<ApiResponse<Map<String, Object>>> uploadRoyaltyStatement(
            @RequestParam("file") MultipartFile file,
            @RequestParam String platform,
            Authentication authentication) {
        try {
            User user = userRepository.findByEmail(authentication.getName()).orElse(null);
            if (user == null) {
                return ResponseEntity.badRequest().body(ApiResponse.error("User not found"));
            }

            if (file.isEmpty()) {
                return ResponseEntity.badRequest().body(ApiResponse.error("File is empty"));
            }

            // Validate PDF
            if (!file.getContentType().contains("pdf") && !file.getOriginalFilename().endsWith(".pdf")) {
                return ResponseEntity.badRequest().body(ApiResponse.error("Only PDF files are accepted"));
            }

            // Note: File persistence is handled by RoyaltyStatementController
            // This endpoint just acknowledges the upload for mobile clients
            Map<String, Object> result = new HashMap<>();
            result.put("filename", file.getOriginalFilename());
            result.put("platform", platform);
            result.put("size", file.getSize());
            result.put("status", "pending");
            result.put("message", "Royalty statement uploaded. OCR processing will begin shortly.");

            return ResponseEntity.ok(ApiResponse.ok(result, "Royalty statement uploaded successfully."));
        } catch (Exception e) {
            return ResponseEntity.internalServerError()
                    .body(ApiResponse.error("Upload failed: " + e.getMessage()));
        }
    }

    public static class ValuationResultDto {
        private Long id;
        private Long filmMetadataId;
        private String platform;
        private String valuationType;
        private BigDecimal minValue;
        private BigDecimal maxValue;
        private String currency;
        private String territory;
        private BigDecimal confidenceScore;
        private String period;
        private Long estimatedViews;
        private String fastChannelSuitability;

        public static ValuationResultDto from(ValuationResult result) {
            ValuationResultDto dto = new ValuationResultDto();
            dto.id = result.getId();
            dto.platform = result.getPlatform();
            dto.valuationType = result.getValuationType();
            dto.minValue = result.getMinValue();
            dto.maxValue = result.getMaxValue();
            dto.currency = result.getCurrency();
            dto.territory = result.getTerritory();
            dto.confidenceScore = result.getConfidenceScore();
            dto.period = result.getPeriod();
            dto.estimatedViews = result.getEstimatedViews();
            dto.fastChannelSuitability = result.getFastChannelSuitability();
            if (result.getFilmMetadata() != null) {
                dto.filmMetadataId = result.getFilmMetadata().getId();
            }
            return dto;
        }

        public Long getId() { return id; }
        public void setId(Long id) { this.id = id; }
        public Long getFilmMetadataId() { return filmMetadataId; }
        public void setFilmMetadataId(Long filmMetadataId) { this.filmMetadataId = filmMetadataId; }
        public String getPlatform() { return platform; }
        public void setPlatform(String platform) { this.platform = platform; }
        public String getValuationType() { return valuationType; }
        public void setValuationType(String valuationType) { this.valuationType = valuationType; }
        public BigDecimal getMinValue() { return minValue; }
        public void setMinValue(BigDecimal minValue) { this.minValue = minValue; }
        public BigDecimal getMaxValue() { return maxValue; }
        public void setMaxValue(BigDecimal maxValue) { this.maxValue = maxValue; }
        public String getCurrency() { return currency; }
        public void setCurrency(String currency) { this.currency = currency; }
        public String getTerritory() { return territory; }
        public void setTerritory(String territory) { this.territory = territory; }
        public BigDecimal getConfidenceScore() { return confidenceScore; }
        public void setConfidenceScore(BigDecimal confidenceScore) { this.confidenceScore = confidenceScore; }
        public String getPeriod() { return period; }
        public void setPeriod(String period) { this.period = period; }
        public Long getEstimatedViews() { return estimatedViews; }
        public void setEstimatedViews(Long estimatedViews) { this.estimatedViews = estimatedViews; }
        public String getFastChannelSuitability() { return fastChannelSuitability; }
        public void setFastChannelSuitability(String s) { this.fastChannelSuitability = s; }
    }

    public static class ValuationResponseData {
        private List<ValuationResultDto> results;
        private String aiSummary;
        private boolean aiEnabled;

        public List<ValuationResultDto> getResults() { return results; }
        public void setResults(List<ValuationResultDto> results) { this.results = results; }
        public String getAiSummary() { return aiSummary; }
        public void setAiSummary(String aiSummary) { this.aiSummary = aiSummary; }
        public boolean isAiEnabled() { return aiEnabled; }
        public void setAiEnabled(boolean aiEnabled) { this.aiEnabled = aiEnabled; }
    }

    public static class DealGradeResponseData {
        private Long dealId;
        private String dealGrade;
        private String gradeDescription;
        private String gradeColor;
        private String aiInsights;
        private boolean aiEnabled;

        public Long getDealId() { return dealId; }
        public void setDealId(Long dealId) { this.dealId = dealId; }
        public String getDealGrade() { return dealGrade; }
        public void setDealGrade(String dealGrade) { this.dealGrade = dealGrade; }
        public String getGradeDescription() { return gradeDescription; }
        public void setGradeDescription(String gradeDescription) { this.gradeDescription = gradeDescription; }
        public String getGradeColor() { return gradeColor; }
        public void setGradeColor(String gradeColor) { this.gradeColor = gradeColor; }
        public String getAiInsights() { return aiInsights; }
        public void setAiInsights(String aiInsights) { this.aiInsights = aiInsights; }
        public boolean isAiEnabled() { return aiEnabled; }
        public void setAiEnabled(boolean aiEnabled) { this.aiEnabled = aiEnabled; }
    }

    /**
     * JSON body for POST /api/v1/valuation/calculate (Phase 2, WS3).
     * The Next.js frontend sends JSON; the old @RequestParam form contract
     * returned 400 for every JSON call, so the valuation page could never
     * calculate. Field names match what the page sends.
     */
    public static class CalculateValuationRequest {
        private Long movieId;
        private String genre;
        private Integer runtimeMinutes;
        private Integer releaseYear;
        private String imdbId;

        public Long getMovieId() { return movieId; }
        public void setMovieId(Long movieId) { this.movieId = movieId; }
        public String getGenre() { return genre; }
        public void setGenre(String genre) { this.genre = genre; }
        public Integer getRuntimeMinutes() { return runtimeMinutes; }
        public void setRuntimeMinutes(Integer runtimeMinutes) { this.runtimeMinutes = runtimeMinutes; }
        public Integer getReleaseYear() { return releaseYear; }
        public void setReleaseYear(Integer releaseYear) { this.releaseYear = releaseYear; }
        public String getImdbId() { return imdbId; }
        public void setImdbId(String imdbId) { this.imdbId = imdbId; }
    }

    /**
     * JSON body for POST /api/v1/valuation/grade-deal (Phase 2, WS3).
     * Same @RequestParam → JSON fix as above. The page now sends the
     * filmMetadataId from the calculated valuation results plus explicit
     * term years and territory (the old page sent free-text "terms" and
     * "amount", which no backend field ever accepted).
     */
    public static class GradeDealRequest {
        private Long filmMetadataId;
        private String platform;
        private BigDecimal offerAmount;
        private Integer termYears;
        private String territory;

        public Long getFilmMetadataId() { return filmMetadataId; }
        public void setFilmMetadataId(Long filmMetadataId) { this.filmMetadataId = filmMetadataId; }
        public String getPlatform() { return platform; }
        public void setPlatform(String platform) { this.platform = platform; }
        public BigDecimal getOfferAmount() { return offerAmount; }
        public void setOfferAmount(BigDecimal offerAmount) { this.offerAmount = offerAmount; }
        public Integer getTermYears() { return termYears; }
        public void setTermYears(Integer termYears) { this.termYears = termYears; }
        public String getTerritory() { return territory; }
        public void setTerritory(String territory) { this.territory = territory; }
    }
}
