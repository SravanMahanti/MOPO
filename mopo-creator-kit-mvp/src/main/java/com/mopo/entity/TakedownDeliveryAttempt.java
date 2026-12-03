package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * One row per takedown delivery attempt — the delivery receipt.
 *
 * <p>A {@link DmcaTakedownNotice}'s {@code status} is a roll-up of the latest
 * attempt recorded here; it is never set to {@code SENT} by logging alone.
 * Channels are {@code EMAIL} (notice sent to the hosting provider) and
 * {@code GOOGLE_REMOVAL} (Google Search Console removal request). Statuses
 * are {@code QUEUED} / {@code SENT} / {@code DELIVERED} / {@code FAILED} /
 * {@code NOT_CONFIGURED} — {@code NOT_CONFIGURED} means no delivery channel
 * was available (no mail provider / no Search Console credentials), so
 * nothing was actually sent or submitted.</p>
 */
@Entity
@Table(name = "takedown_delivery_attempt")
public class TakedownDeliveryAttempt {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "notice_id", nullable = false)
    private DmcaTakedownNotice notice;

    @Column(nullable = false, length = 30)
    private String channel;

    @Column(nullable = false, length = 30)
    private String status;

    @Column(columnDefinition = "TEXT")
    private String providerResponse;

    @Column(nullable = false)
    private LocalDateTime attemptedAt = LocalDateTime.now();

    @Column(nullable = true)
    private LocalDateTime completedAt;

    public TakedownDeliveryAttempt() {
    }

    public TakedownDeliveryAttempt(DmcaTakedownNotice notice, String channel, String status,
                                   String providerResponse) {
        this.notice = notice;
        this.channel = channel;
        this.status = status;
        this.providerResponse = providerResponse;
        this.attemptedAt = LocalDateTime.now();
        this.completedAt = LocalDateTime.now();
    }

    public Long getId() {
        return id;
    }

    public void setId(Long id) {
        this.id = id;
    }

    public DmcaTakedownNotice getNotice() {
        return notice;
    }

    public void setNotice(DmcaTakedownNotice notice) {
        this.notice = notice;
    }

    public String getChannel() {
        return channel;
    }

    public void setChannel(String channel) {
        this.channel = channel;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getProviderResponse() {
        return providerResponse;
    }

    public void setProviderResponse(String providerResponse) {
        this.providerResponse = providerResponse;
    }

    public LocalDateTime getAttemptedAt() {
        return attemptedAt;
    }

    public void setAttemptedAt(LocalDateTime attemptedAt) {
        this.attemptedAt = attemptedAt;
    }

    public LocalDateTime getCompletedAt() {
        return completedAt;
    }

    public void setCompletedAt(LocalDateTime completedAt) {
        this.completedAt = completedAt;
    }
}
