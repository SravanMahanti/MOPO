package com.mopo.controller.api.v1;

import com.mopo.entity.*;
import com.mopo.repository.UserRepository;
import com.mopo.service.CampaignService;
import com.mopo.service.QuizService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * P2b quiz + video-link UGC submission at the HTTP layer: questions are
 * public but never leak the correct answer; one answer per question per
 * user; finishing the quiz awards the COMPLETE_QUIZ entries; fan-art
 * accepts a YouTube/Instagram video link and rejects other hosts.
 */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Transactional
class QuizApiControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CampaignService campaignService;

    @Autowired
    private QuizService quizService;

    @Autowired
    private PasswordEncoder passwordEncoder;

    private User studio;
    private User fan;
    private User otherStudio;
    private Campaign campaign;
    private QuizQuestion q1;
    private QuizQuestion q2;

    @BeforeEach
    void setUp() {
        studio = userRepository.save(new User("Studio Admin", "quiz-studio@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Studio Inc"));
        otherStudio = userRepository.save(new User("Other Studio", "quiz-other@example.com",
                passwordEncoder.encode("password"), UserRole.B2B_USER, "Other Inc"));
        fan = userRepository.save(new User("Fan", "quiz-fan@example.com",
                passwordEncoder.encode("password"), UserRole.B2C_USER, null));

        Campaign c = new Campaign();
        c.setTitle("RRR Quiz Contest");
        c.setDescription("Answer trivia, win premiere tickets");
        c.setCampaignType(CampaignType.PREMIERE_TICKETS);
        c.setCreatedBy(studio);
        campaign = campaignService.createCampaign(c,
                List.of(EntryActionType.COMPLETE_QUIZ, EntryActionType.SUBMIT_FAN_ART));
        campaignService.activateCampaign(campaign.getId());

        List<QuizQuestion> questions = quizService.addQuestions(campaign.getId(), List.of(
                form("Who directed RRR?", "S. S. Rajamouli", "Trivikram", "Sukumar", "Koratala Siva", 0, 10),
                form("RRR released in which year?", "2020", "2021", "2022", "2023", 2, 10)));
        q1 = questions.get(0);
        q2 = questions.get(1);
    }

    private com.mopo.dto.api.QuizQuestionForm form(String question,
            String a, String b, String c, String d, int correctIndex, int points) {
        com.mopo.dto.api.QuizQuestionForm f = new com.mopo.dto.api.QuizQuestionForm();
        f.setQuestion(question);
        f.setOptionA(a);
        f.setOptionB(b);
        f.setOptionC(c);
        f.setOptionD(d);
        f.setCorrectIndex(correctIndex);
        f.setPoints(points);
        return f;
    }

    private String answerJson(long questionId, int selectedIndex) {
        return "{\"questionId\":" + questionId + ",\"selectedIndex\":" + selectedIndex + "}";
    }

    @Test
    void publicQuestionsHideCorrectAnswers() throws Exception {
        mockMvc.perform(get("/api/v1/campaigns/" + campaign.getId() + "/quiz/questions"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.success").value(true))
                .andExpect(jsonPath("$.data.length()").value(2))
                .andExpect(jsonPath("$.data[0].question").value("Who directed RRR?"))
                .andExpect(jsonPath("$.data[0].options.length()").value(4))
                .andExpect(jsonPath("$.data[0].points").value(10))
                .andExpect(jsonPath("$.data[0].correctIndex").doesNotExist());
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void correctAnswerScoresPoints() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q1.getId(), 0)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(true))
                .andExpect(jsonPath("$.data.pointsEarned").value(10))
                .andExpect(jsonPath("$.data.totalPoints").value(10))
                .andExpect(jsonPath("$.data.quizCompleted").value(false));
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void wrongAnswerScoresZero() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q1.getId(), 1)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(false))
                .andExpect(jsonPath("$.data.pointsEarned").value(0))
                .andExpect(jsonPath("$.data.totalPoints").value(0));
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void repeatAnswerIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q1.getId(), 0)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q1.getId(), 0)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void completingQuizAwardsCompleteQuizEntries() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q1.getId(), 0)))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/quiz/answer").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(answerJson(q2.getId(), 2)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.correct").value(true))
                .andExpect(jsonPath("$.data.totalPoints").value(20))
                .andExpect(jsonPath("$.data.quizCompleted").value(true))
                .andExpect(jsonPath("$.data.entriesEarned").value(2))
                .andExpect(jsonPath("$.data.actionType").value("COMPLETE_QUIZ"));

        assertTrue(campaignService.getCompletedActions(campaign.getId(), fan.getId())
                .contains(EntryActionType.COMPLETE_QUIZ));
    }

    @Test
    @WithMockUser(username = "quiz-studio@example.com", roles = "B2B_USER")
    void ownerSeesRankedScores() throws Exception {
        quizService.answerQuestion(campaign.getId(), fan, q1.getId(), 0);
        quizService.answerQuestion(campaign.getId(), fan, q2.getId(), 2);

        mockMvc.perform(get("/api/v1/b2b/campaigns/" + campaign.getId() + "/quiz/scores"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.length()").value(1))
                .andExpect(jsonPath("$.data[0].userId").value(fan.getId().intValue()))
                .andExpect(jsonPath("$.data[0].totalPoints").value(20))
                .andExpect(jsonPath("$.data[0].correctAnswers").value(2))
                .andExpect(jsonPath("$.data[0].answeredCount").value(2));
    }

    @Test
    @WithMockUser(username = "quiz-other@example.com", roles = "B2B_USER")
    void nonOwnerCannotSeeScores() throws Exception {
        mockMvc.perform(get("/api/v1/b2b/campaigns/" + campaign.getId() + "/quiz/scores"))
                .andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(username = "quiz-studio@example.com", roles = "B2B_USER")
    void addQuestionWithBadCorrectIndexIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/b2b/campaigns/" + campaign.getId() + "/quiz/questions").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("[{\"question\":\"Bad?\",\"optionA\":\"a\",\"optionB\":\"b\","
                                + "\"optionC\":\"c\",\"optionD\":\"d\",\"correctIndex\":5,\"points\":10}]"))
                .andExpect(status().isBadRequest());
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void fanArtVideoLinkIsStored() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/submit-fan-art").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\":\"https://www.instagram.com/reel/ABC123/\","
                                + "\"platform\":\"INSTAGRAM\",\"hashtag\":\"#RRRQuiz\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.actionType").value("SUBMIT_FAN_ART"))
                .andExpect(jsonPath("$.data.videoUrl").value("https://www.instagram.com/reel/ABC123/"));

        List<CampaignEntry> submissions = campaignService.getFanArtSubmissions(campaign.getId());
        assertEquals(1, submissions.size());
        assertEquals("https://www.instagram.com/reel/ABC123/", submissions.get(0).getVideoUrl());
        assertEquals("INSTAGRAM", submissions.get(0).getPlatform());
        assertEquals("#RRRQuiz", submissions.get(0).getHashtag());
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void fanArtVideoLinkFromOtherHostIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/submit-fan-art").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"videoUrl\":\"https://example.com/video.mp4\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.success").value(false));
    }

    @Test
    @WithMockUser(username = "quiz-fan@example.com", roles = "B2C_USER")
    void fanArtWithNothingIsRejected() throws Exception {
        mockMvc.perform(post("/api/v1/campaigns/" + campaign.getId() + "/submit-fan-art").with(csrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());
    }
}
