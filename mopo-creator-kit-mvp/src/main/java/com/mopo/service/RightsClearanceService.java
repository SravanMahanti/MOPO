package com.mopo.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.mopo.entity.Movie;
import com.mopo.entity.RightsClearance;
import com.mopo.repository.MovieRepository;
import com.mopo.repository.RightsClearanceRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.*;
import java.util.stream.Collectors;

/**
 * Service for analyzing film rights, chain of title, and clearance readiness.
 * Uses AI (Gemini primary, Claude fallback) to identify gaps, conflicts, and risks.
 */
@Service
public class RightsClearanceService {

    private static final Logger log = LoggerFactory.getLogger(RightsClearanceService.class);

    private static final String SYSTEM_PROMPT = """
        You are an expert film rights clearance lawyer and chain of title specialist.
        Your job is to analyze the rights clearance status of a film and identify gaps, conflicts, and risks.

        Respond ONLY with a JSON object (no markdown fences, no commentary) with this structure:
        {
          "overallScore": 0-100,
          "riskLevel": "LOW" | "MEDIUM" | "HIGH" | "CRITICAL",
          "chainOfTitle": {
            "status": "CLEAN" | "ISSUES_FOUND",
            "gaps": ["gap1", "gap2"],
            "recommendations": ["rec1", "rec2"]
          },
          "territorialRights": {
            "issues": ["issue1", "issue2"],
            "uncleared": ["territory1", "territory2"],
            "recommendations": ["rec1", "rec2"]
          },
          "musicLicensing": {
            "status": "CLEARED" | "PARTIAL" | "UNCLEARED",
            "unresolvedTracks": ["track1", "track2"],
            "estimatedCost": "description",
            "recommendations": ["rec1", "rec2"]
          },
          "talentContracts": {
            "issues": ["issue1", "issue2"],
            "expiredClause": "description if any",
            "recommendations": ["rec1", "rec2"]
          },
          "conflictingClaims": ["claim1", "claim2"],
          "actionItems": ["action1", "action2", "action3"],
          "summary": "Overall 2-3 sentence summary of clearance status"
        }
        """;

    @Autowired
    private AiProviderService aiProviderService;

    @Autowired
    private RightsClearanceRepository rightsClearanceRepository;

    @Autowired
    private MovieRepository movieRepository;

    @Autowired
    private ObjectMapper objectMapper;

    /**
     * Analyze a film's rights clearance status.
     * Calls AI (Gemini first, Claude fallback) and saves results to database.
     */
    public RightsClearance analyzeRights(Long movieId, List<String> territories,
                                        List<String> rightsTypes, Long userId) {
        Optional<Movie> movieOpt = movieRepository.findById(movieId);
        if (movieOpt.isEmpty()) {
            throw new IllegalArgumentException("Movie not found: " + movieId);
        }

        Movie movie = movieOpt.get();
        RightsClearance analysis = new RightsClearance(movieId, movie.getTitle(), userId);
        analysis.setStatus(RightsClearance.Status.ANALYZING);
        analysis.setTerritoriesAnalyzed(serializeList(territories));
        analysis.setRightsTypesChecked(serializeList(rightsTypes));

        analysis = rightsClearanceRepository.save(analysis);

        try {
            String userMessage = buildAnalysisPrompt(movie, territories, rightsTypes);
            Optional<String> response = tryAiCall(userMessage, movie, territories, rightsTypes);

            if (response.isPresent()) {
                RightsClearance result = parseAndSaveAnalysis(analysis, response.get());
                result.setStatus(RightsClearance.Status.COMPLETED);
                result.setCompletedAt(LocalDateTime.now());
                return rightsClearanceRepository.save(result);
            } else {
                analysis.setStatus(RightsClearance.Status.FAILED);
                analysis.setAnalysisResult("{\"error\": \"AI service unavailable\"}");
                return rightsClearanceRepository.save(analysis);
            }

        } catch (Exception e) {
            log.error("Rights clearance analysis failed for movie {}: {}", movieId, e.getMessage());
            analysis.setStatus(RightsClearance.Status.FAILED);
            analysis.setAnalysisResult("{\"error\": \"" + e.getMessage() + "\"}");
            return rightsClearanceRepository.save(analysis);
        }
    }

    /**
     * Try AI via the tiered provider (MEDIUM tier for rights analysis — needs structured reasoning).
     * Falls back to heuristic if no AI providers are configured.
     */
    private Optional<String> tryAiCall(String userMessage, Movie movie, List<String> territories, List<String> rightsTypes) {
        // Use MEDIUM tier — rights clearance needs decent reasoning but isn't the most expensive
        Optional<String> response = aiProviderService.sendMessageMedium(SYSTEM_PROMPT, userMessage);
        if (response.isPresent()) {
            return response;
        }

        // Heuristic fallback when no AI is configured
        log.info("No AI provider available — using heuristic rights clearance analysis");
        return Optional.of(buildHeuristicAnalysis(movie, territories, rightsTypes));
    }

    /**
     * Heuristic fallback: produce a reasonable rights clearance result using
     * movie metadata, territory count, and rights type coverage.
     */
    private String buildHeuristicAnalysis(Movie movie, List<String> territories, List<String> rightsTypes) {
        int score = 50; // base score
        String riskLevel = "MEDIUM";

        // Adjust score based on available metadata
        boolean hasDirector = movie.getDirector() != null && !movie.getDirector().isBlank();
        boolean hasProducer = movie.getProducer() != null && !movie.getProducer().isBlank();
        boolean hasCast = movie.getCast() != null && !movie.getCast().isBlank();

        if (hasDirector) score += 5;
        if (hasProducer) score += 5;
        if (hasCast) score += 5;

        // Fewer territories = easier to clear
        if (territories.size() <= 2) score += 10;
        else if (territories.size() > 5) score -= 10;

        // More rights types checked = more thorough
        if (rightsTypes.size() >= 4) score += 5;

        // Clamp
        score = Math.max(10, Math.min(90, score));

        if (score >= 70) riskLevel = "LOW";
        else if (score >= 40) riskLevel = "MEDIUM";
        else riskLevel = "HIGH";

        List<String> gaps = new ArrayList<>();
        List<String> actions = new ArrayList<>();

        if (!hasProducer) {
            gaps.add("No producer information on file — chain of title may be incomplete");
            actions.add("Obtain and verify producer agreements and chain of title documents");
        }
        if (territories.size() > 3) {
            gaps.add("Multiple territories requested — each requires separate distribution rights verification");
            actions.add("Engage local counsel in each territory to verify distribution agreements");
        }
        if (rightsTypes.stream().anyMatch(r -> r.toLowerCase().contains("music"))) {
            actions.add("Verify both sync and master rights for all music cues in the film");
        }
        if (rightsTypes.stream().anyMatch(r -> r.toLowerCase().contains("digital") || r.toLowerCase().contains("svod"))) {
            actions.add("Confirm digital/SVOD holdback windows do not conflict with theatrical release");
        }

        actions.add("Review all talent agreements for territory-specific residual obligations");
        actions.add("Confirm E&O insurance coverage for all requested territories");

        String territoriesStr = territories.stream().map(t -> "\"" + t + "\"").collect(Collectors.joining(", "));
        String gapsJson = gaps.stream().map(g -> "\"" + g.replace("\"", "'") + "\"").collect(Collectors.joining(", "));
        String actionsJson = actions.stream().map(a -> "\"" + a.replace("\"", "'") + "\"").collect(Collectors.joining(", "));

        return String.format("""
            {
              "overallScore": %d,
              "riskLevel": "%s",
              "chainOfTitle": {
                "status": "%s",
                "gaps": [%s],
                "recommendations": ["Obtain full chain of title documentation", "Verify all assignment agreements are properly executed"]
              },
              "territorialRights": {
                "issues": ["Automated analysis — manual verification recommended for each territory"],
                "uncleared": [%s],
                "recommendations": ["Engage local counsel for territory-specific verification"]
              },
              "musicLicensing": {
                "status": "PARTIAL",
                "unresolvedTracks": ["Full music cue sheet review required"],
                "estimatedCost": "Varies by territory and usage",
                "recommendations": ["Obtain complete music cue sheet", "Verify sync and master rights for all tracks"]
              },
              "talentContracts": {
                "issues": ["Talent contract review recommended for residual obligations"],
                "expiredClause": "Manual review required",
                "recommendations": ["Review SAG-AFTRA and DGA residual schedules", "Confirm likeness rights for all key talent"]
              },
              "conflictingClaims": [],
              "actionItems": [%s],
              "summary": "Heuristic analysis based on available metadata. Score: %d/100 (%s risk). A full AI-powered analysis with detailed document review is recommended for production use."
            }
            """, score, riskLevel,
                gaps.isEmpty() ? "CLEAN" : "ISSUES_FOUND",
                gapsJson, territoriesStr, actionsJson,
                score, riskLevel);
    }

    /**
     * Build the AI prompt from movie and clearance context.
     */
    private String buildAnalysisPrompt(Movie movie, List<String> territories, List<String> rightsTypes) {
        StringBuilder sb = new StringBuilder();
        sb.append("Analyze film rights clearance for:\n\n");
        sb.append("Movie: ").append(movie.getTitle()).append("\n");
        sb.append("Director: ").append(movie.getDirector()).append("\n");
        sb.append("Producer: ").append(movie.getProducer()).append("\n");
        sb.append("Cast: ").append(movie.getCast()).append("\n");
        sb.append("Release Date: ").append(movie.getReleaseDate()).append("\n");
        sb.append("Budget: ").append(movie.getBudget()).append("\n\n");

        sb.append("Territories to verify: ").append(String.join(", ", territories)).append("\n");
        sb.append("Rights types to check: ").append(String.join(", ", rightsTypes)).append("\n\n");

        sb.append("Please analyze:\n");
        sb.append("1. Chain of title completeness and any documentation gaps\n");
        sb.append("2. Territorial rights status and any conflicts\n");
        sb.append("3. Music licensing status (both sync and master rights)\n");
        sb.append("4. Talent contracts and residual obligations\n");
        sb.append("5. Any conflicting claims or disputed rights\n");
        sb.append("6. Specific action items to complete clearance\n\n");

        sb.append("Score readiness (0-100) where 100 = completely cleared, all territories, all rights.\n");

        return sb.toString();
    }

    /**
     * Parse AI response and extract structured data.
     */
    private RightsClearance parseAndSaveAnalysis(RightsClearance analysis, String aiResponse) {
        try {
            JsonNode root = objectMapper.readTree(aiResponse);

            // Extract score and risk level
            if (root.has("overallScore")) {
                analysis.setOverallScore(root.get("overallScore").asInt());
            }

            if (root.has("riskLevel")) {
                String riskStr = root.get("riskLevel").asText();
                try {
                    analysis.setRiskLevel(RightsClearance.RiskLevel.valueOf(riskStr));
                } catch (IllegalArgumentException e) {
                    log.warn("Invalid risk level: {}", riskStr);
                    analysis.setRiskLevel(RightsClearance.RiskLevel.MEDIUM);
                }
            }

            // Store full analysis as JSON
            analysis.setAnalysisResult(aiResponse);

            return analysis;

        } catch (Exception e) {
            log.error("Failed to parse AI response: {}", e.getMessage());
            analysis.setAnalysisResult(aiResponse);
            analysis.setOverallScore(0);
            analysis.setRiskLevel(RightsClearance.RiskLevel.CRITICAL);
            return analysis;
        }
    }

    /**
     * Retrieve a specific clearance analysis by ID.
     */
    public Optional<RightsClearance> getAnalysis(Long id) {
        return rightsClearanceRepository.findById(id);
    }

    /**
     * Get all analyses for a user, ordered by most recent.
     */
    public List<RightsClearance> getHistoryByUser(Long userId) {
        return rightsClearanceRepository.findByRequestedBy(userId);
    }

    /**
     * Get most recent analysis for a specific movie.
     */
    public Optional<RightsClearance> getMostRecentForMovie(Long movieId) {
        return rightsClearanceRepository.findMostRecentByMovieId(movieId);
    }

    /**
     * Serialize a list to JSON.
     */
    private String serializeList(List<String> list) {
        try {
            return objectMapper.writeValueAsString(list);
        } catch (Exception e) {
            log.error("Failed to serialize list: {}", e.getMessage());
            return "[]";
        }
    }

    /**
     * Deserialize a JSON list.
     */
    public List<String> deserializeList(String json) {
        try {
            return objectMapper.readValue(json,
                objectMapper.getTypeFactory().constructCollectionType(List.class, String.class));
        } catch (Exception e) {
            log.error("Failed to deserialize list: {}", e.getMessage());
            return new ArrayList<>();
        }
    }

    /**
     * Get analysis result as parsed JSON.
     */
    public Optional<JsonNode> getAnalysisAsJson(Long id) {
        return rightsClearanceRepository.findById(id).flatMap(analysis -> {
            try {
                return Optional.of(objectMapper.readTree(analysis.getAnalysisResult()));
            } catch (Exception e) {
                log.error("Failed to parse analysis result: {}", e.getMessage());
                return Optional.empty();
            }
        });
    }
}
