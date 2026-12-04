package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One user's answer to one quiz question (P2b). One answer per question
 * per user — enforced by the unique constraint and by the service check.
 */
@Entity
@Table(name = "quiz_answer",
        uniqueConstraints = @UniqueConstraint(
                name = "uq_quiz_answer",
                columnNames = {"campaign_id", "question_id", "user_id"}))
public class QuizAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "campaign_id")
    private Campaign campaign;

    @ManyToOne(optional = false)
    @JoinColumn(name = "question_id")
    private QuizQuestion question;

    @ManyToOne(optional = false)
    @JoinColumn(name = "user_id")
    private User user;

    @Column(nullable = false)
    private int selectedIndex;

    @Column(nullable = false)
    private boolean correct;

    @Column(nullable = false)
    private int pointsEarned;

    private LocalDateTime answeredAt;

    public QuizAnswer() {
        this.answeredAt = LocalDateTime.now();
    }

    public QuizAnswer(Campaign campaign, QuizQuestion question, User user,
                      int selectedIndex, boolean correct, int pointsEarned) {
        this.campaign = campaign;
        this.question = question;
        this.user = user;
        this.selectedIndex = selectedIndex;
        this.correct = correct;
        this.pointsEarned = pointsEarned;
        this.answeredAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public Campaign getCampaign() { return campaign; }
    public void setCampaign(Campaign campaign) { this.campaign = campaign; }

    public QuizQuestion getQuestion() { return question; }
    public void setQuestion(QuizQuestion question) { this.question = question; }

    public User getUser() { return user; }
    public void setUser(User user) { this.user = user; }

    public int getSelectedIndex() { return selectedIndex; }
    public void setSelectedIndex(int selectedIndex) { this.selectedIndex = selectedIndex; }

    public boolean isCorrect() { return correct; }
    public void setCorrect(boolean correct) { this.correct = correct; }

    public int getPointsEarned() { return pointsEarned; }
    public void setPointsEarned(int pointsEarned) { this.pointsEarned = pointsEarned; }

    public LocalDateTime getAnsweredAt() { return answeredAt; }
    public void setAnsweredAt(LocalDateTime answeredAt) { this.answeredAt = answeredAt; }
}
