package com.mopo.controller.api.v1;

import com.mopo.dto.api.ApiResponse;
import com.mopo.entity.User;
import com.mopo.repository.UserRepository;
import com.mopo.service.QuizService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * P2b quiz — fan side. Questions are public (without correct answers);
 * answering needs a signed-in user. Answering every question completes
 * the campaign's COMPLETE_QUIZ entry action when it is enabled.
 */
@RestController
@RequestMapping("/api/v1/campaigns/{id}/quiz")
@Tag(name = "Quiz", description = "Campaign quiz questions and scoring")
public class QuizApiController {

    private final QuizService quizService;
    private final UserRepository userRepository;

    public QuizApiController(QuizService quizService, UserRepository userRepository) {
        this.quizService = quizService;
        this.userRepository = userRepository;
    }

    @GetMapping("/questions")
    @Operation(summary = "List quiz questions without correct answers")
    public ResponseEntity<ApiResponse<List<Map<String, Object>>>> listQuestions(@PathVariable Long id) {
        try {
            return ResponseEntity.ok(ApiResponse.ok(quizService.listPublicQuestions(id)));
        } catch (IllegalArgumentException e) {
            return ResponseEntity.status(404).body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to list quiz questions: " + e.getMessage()));
        }
    }

    @PostMapping("/answer")
    @Operation(summary = "Answer one quiz question")
    public ResponseEntity<ApiResponse<Map<String, Object>>> answer(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body,
            Authentication authentication) {
        try {
            User user = getRequiredUser(authentication);
            if (body == null || body.get("questionId") == null || body.get("selectedIndex") == null) {
                return ResponseEntity.badRequest()
                        .body(ApiResponse.error("questionId and selectedIndex are required"));
            }
            Long questionId = ((Number) body.get("questionId")).longValue();
            int selectedIndex = ((Number) body.get("selectedIndex")).intValue();

            QuizService.QuizResult result = quizService.answerQuestion(id, user, questionId, selectedIndex);

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("correct", result.correct());
            data.put("pointsEarned", result.pointsEarned());
            data.put("totalPoints", result.totalPoints());
            data.put("correctAnswers", result.correctAnswers());
            data.put("answeredCount", result.answeredCount());
            data.put("questionCount", result.questionCount());
            data.put("quizCompleted", result.quizCompleted());
            if (result.quizCompleted()) {
                data.put("entriesEarned", result.entriesEarned());
                data.put("actionType", "COMPLETE_QUIZ");
            }
            return ResponseEntity.ok(ApiResponse.ok(data));
        } catch (IllegalStateException | IllegalArgumentException e) {
            return ResponseEntity.badRequest().body(ApiResponse.error(e.getMessage()));
        } catch (Exception e) {
            return ResponseEntity.badRequest()
                    .body(ApiResponse.error("Failed to answer quiz question: " + e.getMessage()));
        }
    }

    private User getRequiredUser(Authentication authentication) {
        if (authentication == null) {
            throw new IllegalStateException("Not authenticated");
        }
        return userRepository.findByEmail(authentication.getName())
                .orElseThrow(() -> new IllegalStateException("User not found"));
    }
}
