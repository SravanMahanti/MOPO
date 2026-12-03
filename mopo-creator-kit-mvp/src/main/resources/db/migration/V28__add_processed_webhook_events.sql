-- V28: Stripe webhook idempotency — record processed event IDs (Phase 1)
--
-- A retried checkout.session.completed used to create a second
-- user_subscription row. The event_id UNIQUE constraint is the backstop for
-- the check-then-insert dedup in StripeService.handleWebhookEvent: a
-- concurrent duplicate delivery fails its insert and rolls back, so the net
-- state is exactly one processed event and one subscription.
-- Plans / Stripe price IDs are NOT changed here (still seeded by V6).

CREATE TABLE processed_webhook_event (
    id          BIGSERIAL PRIMARY KEY,
    event_id    VARCHAR(255) NOT NULL UNIQUE,
    event_type  VARCHAR(100),
    received_at TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_processed_webhook_event_type ON processed_webhook_event(event_type);
