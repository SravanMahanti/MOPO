package com.mopo.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.OneToOne;

import java.time.LocalDateTime;

/**
 * The in-app record of one alert raised for a high-confidence
 * {@link LeakFinding}. Exactly one alert exists per finding: it is created
 * the first time the finding crosses the high-confidence threshold, and
 * never re-created for the same finding.
 *
 * <p>{@code channel} names how the owner was told. In v1 the only channel is
 * {@code EMAIL_STUB} — there is still no mail provider, so the email itself
 * is only logged by {@code LoggingLeakAlertSender} (same pattern as
 * {@code LoggingVerificationEmailSender}); this row is the durable,
 * in-app-visible record that the alert fired. When a real mail provider is
 * chosen, add a {@code EMAIL} channel and a real sender.</p>
 */
@Entity
public class PiracyAlert {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @OneToOne
    @JoinColumn(name = "finding_id", nullable = false, unique = true)
    private LeakFinding finding;

    @ManyToOne
    @JoinColumn(name = "user_id", nullable = false)
    private User user;

    @Column(nullable = false)
    private String channel;

    @Column(length = 1000)
    private String message;

    @Column(nullable = false)
    private LocalDateTime sentAt = LocalDateTime.now();

    public PiracyAlert() {
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public LeakFinding getFinding() {
        return finding;
    }

    public void setFinding(LeakFinding finding) {
        this.finding = finding;
    }

    public User getUser() {
        return user;
    }

    public void setUser(User user) {
        this.user = user;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }

    public LocalDateTime getSentAt() {
        return sentAt;
    }

    public void setSentAt(LocalDateTime sentAt) {
        this.sentAt = sentAt;
    }
}
