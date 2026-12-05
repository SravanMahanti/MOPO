package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One quiz question on a campaign (P2b). The question bank for a quiz
 * contest; trivia facts (IMDb item 1) are the natural source of questions.
 * The correct answer is never sent to the public questions endpoint.
 */
@Entity
@Table(name = "quiz_question")
public class QuizQuestion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "campaign_id")
    private Campaign campaign;

    @Column(length = 1000, nullable = false)
    private String question;

    @Column(name = "option_a", length = 500, nullable = false)
    private String optionA;

    @Column(name = "option_b", length = 500, nullable = false)
    private String optionB;

    @Column(name = "option_c", length = 500, nullable = false)
    private String optionC;

    @Column(name = "option_d", length = 500, nullable = false)
    private String optionD;

    @Column(nullable = false)
    private int correctIndex;

    @Column(nullable = false)
    private int points = 10;

    private LocalDateTime createdAt;

    public QuizQuestion() {
        this.createdAt = LocalDateTime.now();
    }

    public QuizQuestion(Campaign campaign, String question,
                        String optionA, String optionB, String optionC, String optionD,
                        int correctIndex, int points) {
        this.campaign = campaign;
        this.question = question;
        this.optionA = optionA;
        this.optionB = optionB;
        this.optionC = optionC;
        this.optionD = optionD;
        this.correctIndex = correctIndex;
        this.points = points;
        this.createdAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Campaign getCampaign() { return campaign; }
    public void setCampaign(Campaign campaign) { this.campaign = campaign; }

    public String getQuestion() { return question; }
    public void setQuestion(String question) { this.question = question; }

    public String getOptionA() { return optionA; }
    public void setOptionA(String optionA) { this.optionA = optionA; }

    public String getOptionB() { return optionB; }
    public void setOptionB(String optionB) { this.optionB = optionB; }

    public String getOptionC() { return optionC; }
    public void setOptionC(String optionC) { this.optionC = optionC; }

    public String getOptionD() { return optionD; }
    public void setOptionD(String optionD) { this.optionD = optionD; }

    public int getCorrectIndex() { return correctIndex; }
    public void setCorrectIndex(int correctIndex) { this.correctIndex = correctIndex; }

    public int getPoints() { return points; }
    public void setPoints(int points) { this.points = points; }

    public LocalDateTime getCreatedAt() { return createdAt; }
    public void setCreatedAt(LocalDateTime createdAt) { this.createdAt = createdAt; }

    /** Options in display order, without the correct answer marked.
     * Derived from optionA–optionD; NOT a persistent column. Marked
     * {@code @Transient} so Hibernate never maps it to an {@code options}
     * column (a missing-column validation failure here kills startup). */
    @Transient
    public java.util.List<String> getOptions() {
        return java.util.List.of(optionA, optionB, optionC, optionD);
    }
}
