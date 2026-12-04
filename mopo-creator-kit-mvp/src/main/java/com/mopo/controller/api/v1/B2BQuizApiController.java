package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.dto.api.QuizQuestionForm;
import com.mopo.entity.Campaign;
import com.mopo.entity.QuizQuestion;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignService;
import com.mopo.service.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * P2b quiz — studio side. Only the campaign's owner (or an admin) may add
 * questions or see the ranked scores.
 */
@RestController
@RequestMapping("/api/v1/b2b/campaigns/{id}/quiz")
@Tag(name = "Quiz (B2B)", description = "Campaign quiz management for studios")
public class B2BQuizApiController {

    private final QuizService quizService;
    private final CampaignService campaignService;
    private final UserRepository userRepository;

    public B2BQuizApiController(QuizService quizService,
                                CampaignService campaignService,
                                UserRepository userRepository) {
        this.quizService = quizService;
        this.campaignService = campaignService;
        this.userRepository = userRepository;
    }

    @PostMapping("/questions")
    @Operation(summary = "Add quiz questions to a campaign")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> addQuestions(
            @PathVariable Long id,
            @RequestBody List<QuizQuestionForm> questions,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            if (!isOwnerOrAdmin(id, user)) {
                return ResponseEntity.notFound().build();
            }
            List<QuizQuestion> saved = quizService.addQuestions(id, questions);
            List<Map<String, Object>> data = saved.stream().map(q -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("id", q.getId());
                m.put("question", q.getQuestion());
                m.put("options", q.getOptions());
                m.put("correctIndex", q.getCorrectIndex());
                m.put("points", q.getPoints());
                return m;
            }).toList();
            return ResponseEntity.ok(ApiResponse.ok(data, saved.size() + " question(s) added."));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to add quiz questions: " + e.getMessage()));
        }
    }

    @GetMapping("/scores")
    @Operation(summary = "Ranked quiz scores for a campaign")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> getScores(
            @PathVariable Long id,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            if (!isOwnerOrAdmin(id, user)) {
                return ResponseEntity.notFound().build();
            }
            return ResponseEntity.ok(ApiResponse.ok(quizService.getScores(id)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to get quiz scores: " + e.getMessage()));
        }
    }

    private boolean isOwnerOrAdmin(Long campaignId, User user) {
        Optional<Campaign> campaignOpt = campaignService.findById(campaignId);
        if (campaignOpt.isEmpty()) {
            return false;
        }
        Campaign campaign = campaignOpt.get();
        return campaign.getCreatedBy() != null
                && campaign.getCreatedBy().getId().equals(user.getId())
                || user.getRole() == com.mopo.entity.UserRole.ADMIN;
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
