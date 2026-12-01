-- V32: Takedown delivery receipts + re-check columns (Phase 2)
-- One row per delivery attempt (see TakedownDeliveryAttempt). The notice's
-- status is a roll-up of the latest attempt here — never SENT by logging
-- alone. Re-check columns record the last observed HTTP status of the
-- infringing URL (see TakedownRecheckService).

CREATE TABLE IF NOT EXISTS takedown_delivery_attempt (
    id BIGSERIAL PRIMARY KEY,
    notice_id BIGINT NOT NULL REFERENCES dmca_takedown_notice(id),
    channel VARCHAR(30) NOT NULL,
    status VARCHAR(30) NOT NULL,
    provider_response TEXT,
    attempted_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_takedown_attempt_notice ON takedown_delivery_attempt(notice_id);

ALTER TABLE dmca_takedown_notice ADD COLUMN IF NOT EXISTS last_recheck_status_code INTEGER;
ALTER TABLE dmca_takedown_notice ADD COLUMN IF NOT EXISTS last_rechecked_at TIMESTAMP;
