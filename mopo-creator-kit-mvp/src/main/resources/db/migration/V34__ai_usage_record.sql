-- V34: AI usage metering records (Phase 2, Workstream 2)
-- One row per metered AI call, per user (see AiUsageRecord). The monthly
-- cap is enforced in AiUsageMeteringService from the configured per-tier
-- caps in application.properties; this table is only the record, it
-- carries no cap values itself.

CREATE TABLE IF NOT EXISTS ai_usage_record (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    feature VARCHAR(40) NOT NULL,
    ai_tier VARCHAR(20) NOT NULL DEFAULT 'CHEAP',
    units INTEGER NOT NULL DEFAULT 1,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_ai_usage_user_created ON ai_usage_record(user_id, created_at);
