-- V6: Campaign Analytics -- user demographics + campaign view tracking

-----------------------------------------------------------
-- Add demographic fields to users for fan analytics
-----------------------------------------------------------
ALTER TABLE users ADD COLUMN IF NOT EXISTS city VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS state VARCHAR(100);
ALTER TABLE users ADD COLUMN IF NOT EXISTS gender VARCHAR(20);
ALTER TABLE users ADD COLUMN IF NOT EXISTS date_of_birth DATE;

CREATE INDEX IF NOT EXISTS idx_users_city ON users(city);
CREATE INDEX IF NOT EXISTS idx_users_gender ON users(gender);

-----------------------------------------------------------
-- campaign_view (tracks page views for engagement funnel)
-----------------------------------------------------------
CREATE TABLE campaign_view (
    id            BIGSERIAL PRIMARY KEY,
    campaign_id   BIGINT NOT NULL REFERENCES campaign(id) ON DELETE CASCADE,
    user_id       BIGINT REFERENCES users(id),
    viewed_at     TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_cv_campaign ON campaign_view(campaign_id);
CREATE INDEX idx_cv_user ON campaign_view(user_id);
CREATE INDEX idx_cv_campaign_user ON campaign_view(campaign_id, user_id);
