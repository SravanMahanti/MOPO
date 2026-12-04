package com.mopo.service;

import com.mopo.dto.api.QuizQuestionForm;
import com.mopo.entity.*;
import com.mopo.repository.*;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;

/**
 * P2b quiz: questions live on the campaign, fans answer one question at a
 * time, points accumulate per user. Answering every question completes
 * the COMPLETE_QUIZ entry action (when the campaign enables it), so the
 * quiz feeds the existing giveaway entry flow instead of running beside it.
 */
@Service
public class QuizService {

    private final CampaignRepository campaignRepository;
    private final QuizQuestionRepository questionRepository;
    private final QuizAnswerRepository answerRepository;
    private final UserRepository userRepository;
    private final CampaignService campaignService;

    public QuizService(CampaignRepository campaignRepository,
                       QuizQuestionRepository questionRepository,
                       QuizAnswerRepository answerRepository,
                       UserRepository userRepository,
                       CampaignService campaignService) {
        this.campaignRepository = campaignRepository;
        this.questionRepository = questionRepository;
        this.answerRepository = answerRepository;
        this.userRepository = userRepository;
        this.campaignService = campaignService;
    }

    /** Questions for a campaign WITHOUT the correct answers (public). */
    public List<Map<String, Object>> listPublicQuestions(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        return questionRepository.findByCampaignIdOrderByIdAsc(campaign.getId()).stream()
                .map(q -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", q.getId());
                    m.put("question", q.getQuestion());
                    m.put("options", q.getOptions());
                    m.put("points", q.getPoints());
                    return m;
                })
                .toList();
    }

    /** Studio adds questions to one of its campaigns. */
    @Transactional
    public List<QuizQuestion> addQuestions(Long campaignId, List<QuizQuestionForm> forms) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        if (forms == null || forms.isEmpty()) {
            throw new IllegalArgumentException("At least one question is required");
        }
        List<QuizQuestion> saved = new ArrayList<>();
        for (QuizQuestionForm form : forms) {
            saved.add(questionRepository.save(toQuestion(campaign, form)));
        }
        return saved;
    }

    private QuizQuestion toQuestion(Campaign campaign, QuizQuestionForm form) {
        if (form == null || form.getQuestion() == null || form.getQuestion().isBlank()) {
            throw new IllegalArgumentException("Each question needs question text");
        }
        for (String option : List.of(form.getOptionA(), form.getOptionB(),
                form.getOptionC(), form.getOptionD())) {
            if (option == null || option.isBlank()) {
                throw new IllegalArgumentException("Each question needs four non-empty options");
            }
        }
        if (form.getCorrectIndex() == null || form.getCorrectIndex() < 0 || form.getCorrectIndex() > 3) {
            throw new IllegalArgumentException("correctIndex must be 0-3");
        }
        int points = form.getPoints() == null ? 10 : form.getPoints();
        if (points <= 0) {
            throw new IllegalArgumentException("points must be positive");
        }
        return new QuizQuestion(campaign, form.getQuestion().trim(),
                form.getOptionA().trim(), form.getOptionB().trim(),
                form.getOptionC().trim(), form.getOptionD().trim(),
                form.getCorrectIndex(), points);
    }

    /** Answer one question. One answer per question per user (repeat → 400). */
    @Transactional
    public QuizResult answerQuestion(Long campaignId, User user, Long questionId, Integer selectedIndex) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        if (!campaign.isLive()) {
            throw new IllegalStateException("Campaign is not currently accepting entries");
        }
        QuizQuestion question = questionRepository.findById(questionId)
                .orElseThrow(() -> new IllegalArgumentException("Question not found"));
        if (!question.getCampaign().getId().equals(campaignId)) {
            throw new IllegalArgumentException("Question does not belong to this campaign");
        }
        if (selectedIndex == null || selectedIndex < 0 || selectedIndex > 3) {
            throw new IllegalArgumentException("selectedIndex must be 0-3");
        }
        if (answerRepository.existsByCampaignIdAndQuestionIdAndUserId(campaignId, questionId, user.getId())) {
            throw new IllegalStateException("You have already answered this question");
        }

        boolean correct = selectedIndex == question.getCorrectIndex();
        int pointsEarned = correct ? question.getPoints() : 0;
        answerRepository.save(new QuizAnswer(campaign, question, user,
                selectedIndex, correct, pointsEarned));

        long totalPoints = answerRepository.sumPointsByCampaignAndUser(campaignId, user.getId());
        long correctAnswers = answerRepository.countCorrectByCampaignIdAndUserId(campaignId, user.getId());
        long answeredCount = answerRepository.countByCampaignIdAndUserId(campaignId, user.getId());
        long questionCount = questionRepository.countByCampaignId(campaignId);

        // Completing the whole quiz completes the COMPLETE_QUIZ entry
        // action (when the campaign enables it) — the quiz is how a fan
        // earns those entries. Already-completed / not-enabled is fine:
        // the score still counts, only the entry award is skipped.
        boolean quizCompleted = questionCount > 0 && answeredCount >= questionCount;
        int entriesEarned = 0;
        if (quizCompleted) {
            try {
                CampaignEntry entry = campaignService.enterCampaign(
                        campaignId, user, EntryActionType.COMPLETE_QUIZ);
                entriesEarned = entry.getEntriesEarned();
            } catch (IllegalStateException | IllegalArgumentException ignored) {
                // Already completed, or the campaign does not enable
                // COMPLETE_QUIZ — the quiz score still stands.
            }
        }

        return new QuizResult(correct, pointsEarned, totalPoints, correctAnswers,
                answeredCount, questionCount, quizCompleted, entriesEarned);
    }

    /** Ranked scores for a campaign: total points desc, then correct desc. */
    public List<Map<String, Object>> getScores(Long campaignId) {
        Campaign campaign = campaignRepository.findById(campaignId)
                .orElseThrow(() -> new IllegalArgumentException("Campaign not found"));
        List<Long> userIds = answerRepository.findDistinctUserIdsByCampaignId(campaign.getId());
        List<Map<String, Object>> scores = new ArrayList<>();
        for (Long userId : userIds) {
            Map<String, Object> row = new LinkedHashMap<>();
            row.put("userId", userId);
            row.put("userName", userRepository.findById(userId)
                    .map(User::getName).orElse("Unknown"));
            row.put("totalPoints", answerRepository.sumPointsByCampaignAndUser(campaignId, userId));
            row.put("correctAnswers", answerRepository.countCorrectByCampaignIdAndUserId(campaignId, userId));
            row.put("answeredCount", answerRepository.countByCampaignIdAndUserId(campaignId, userId));
            scores.add(row);
        }
        scores.sort(Comparator
                .comparingLong((Map<String, Object> r) -> ((Number) r.get("totalPoints")).longValue()).reversed()
                .thenComparing(Comparator
                        .comparingLong((Map<String, Object> r) -> ((Number) r.get("correctAnswers")).longValue())
                        .reversed()));
        return scores;
    }

    /** One user's total quiz points on a campaign (0 when unanswered). */
    public long getTotalPoints(Long campaignId, Long userId) {
        return answerRepository.sumPointsByCampaignAndUser(campaignId, userId);
    }

    /** Result of one answer, plus the running totals for the user. */
    public record QuizResult(boolean correct, int pointsEarned, long totalPoints,
                             long correctAnswers, long answeredCount, long questionCount,
                             boolean quizCompleted, int entriesEarned) {
    }
}
