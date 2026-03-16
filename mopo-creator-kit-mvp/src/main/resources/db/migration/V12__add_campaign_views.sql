-- V12: Campaign view tracking for engagement funnel analytics

CREATE TABLE campaign_view (
    id            BIGSERIAL PRIMARY KEY,
    campaign_id   BIGINT NOT NULL REFERENCES campaign(id) ON DELETE CASCADE,
    user_id       BIGINT REFERENCES users(id),
    viewed_at     TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_cv_campaign ON campaign_view(campaign_id);
CREATE INDEX idx_cv_user ON campaign_view(user_id);
CREATE INDEX idx_cv_campaign_user ON campaign_view(campaign_id, user_id);
