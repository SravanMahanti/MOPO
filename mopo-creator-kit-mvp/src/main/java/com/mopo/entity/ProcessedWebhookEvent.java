package com.mopo.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;

/**
 * Records Stripe webhook event IDs that have already been processed, so a
 * retried delivery (Stripe retries any non-2xx response) can never create a
 * second {@link UserSubscription} or apply the same change twice.
 *
 * <p>The {@code event_id} column is UNIQUE: it is the backstop for the
 * check-then-insert in {@code StripeService.handleWebhookEvent}. If two
 * identical deliveries are processed concurrently, both pass the
 * exists-check, but the second one's insert fails on the unique constraint
 * and its transaction rolls back — including any subscription row it
 * created — so the net state is exactly one processed event. The failed
 * delivery returns 500, Stripe retries it, and the retry then hits the
 * exists-check and returns 200.
 *
 * <p>Rows are append-only and never deleted by the application; they are
 * small (one row per webhook delivery) and are the audit trail for billing.
 */
@Entity
@Table(name = "processed_webhook_event")
public class ProcessedWebhookEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 255)
    private String eventId;

    @Column(length = 100)
    private String eventType;

    private LocalDateTime receivedAt;

    public ProcessedWebhookEvent() {
        this.receivedAt = LocalDateTime.now();
    }

    public ProcessedWebhookEvent(String eventId, String eventType) {
        this.eventId = eventId;
        this.eventType = eventType;
        this.receivedAt = LocalDateTime.now();
    }

    public Long getId() { return id; }
    public void setId(Long id) { this.id = id; }

    public String getEventId() { return eventId; }
    public void setEventId(String eventId) { this.eventId = eventId; }

    public String getEventType() { return eventType; }
    public void setEventType(String eventType) { this.eventType = eventType; }

    public LocalDateTime getReceivedAt() { return receivedAt; }
    public void setReceivedAt(LocalDateTime receivedAt) { this.receivedAt = receivedAt; }
}
