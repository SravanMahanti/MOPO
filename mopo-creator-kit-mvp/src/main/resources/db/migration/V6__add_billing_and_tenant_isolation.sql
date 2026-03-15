-- V6: Production deployment -- Stripe billing, multi-tenant isolation, admin role support

-----------------------------------------------------------
-- subscription_plan (defines available billing tiers)
-----------------------------------------------------------
CREATE TABLE subscription_plan (
    id                   BIGSERIAL PRIMARY KEY,
    tier                 VARCHAR(50) NOT NULL UNIQUE,
    name                 VARCHAR(255) NOT NULL,
    description          VARCHAR(500),
    monthly_price_usd    NUMERIC(10,2) NOT NULL,
    stripe_price_id      VARCHAR(255),
    max_campaigns        INTEGER,
    max_movies           INTEGER,
    piracy_detection     BOOLEAN DEFAULT FALSE,
    ai_valuation         BOOLEAN DEFAULT FALSE,
    advanced_analytics   BOOLEAN DEFAULT FALSE,
    active               BOOLEAN DEFAULT TRUE,
    created_at           TIMESTAMP DEFAULT NOW()
);

-----------------------------------------------------------
-- user_subscription (tracks each user's active subscription)
-----------------------------------------------------------
CREATE TABLE user_subscription (
    id                       BIGSERIAL PRIMARY KEY,
    user_id                  BIGINT NOT NULL REFERENCES users(id),
    plan_id                  BIGINT NOT NULL REFERENCES subscription_plan(id),
    status                   VARCHAR(50) NOT NULL DEFAULT 'INCOMPLETE',
    stripe_subscription_id   VARCHAR(255),
    stripe_customer_id       VARCHAR(255),
    current_period_start     TIMESTAMP,
    current_period_end       TIMESTAMP,
    cancelled_at             TIMESTAMP,
    created_at               TIMESTAMP DEFAULT NOW(),
    updated_at               TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_user_subscription_user ON user_subscription(user_id);
CREATE INDEX idx_user_subscription_status ON user_subscription(status);
CREATE INDEX idx_user_subscription_stripe ON user_subscription(stripe_subscription_id);

-----------------------------------------------------------
-- Add Stripe + subscription columns to users
-----------------------------------------------------------
ALTER TABLE users ADD COLUMN IF NOT EXISTS stripe_customer_id VARCHAR(255);
ALTER TABLE users ADD COLUMN IF NOT EXISTS subscription_tier VARCHAR(50);

-----------------------------------------------------------
-- Multi-tenant isolation: add owner_id to promotion
-----------------------------------------------------------
ALTER TABLE promotion ADD COLUMN IF NOT EXISTS owner_id BIGINT REFERENCES users(id);
CREATE INDEX IF NOT EXISTS idx_promotion_owner ON promotion(owner_id);

-----------------------------------------------------------
-- Seed default subscription plans
-----------------------------------------------------------
INSERT INTO subscription_plan (tier, name, description, monthly_price_usd, max_campaigns, max_movies, piracy_detection, ai_valuation, advanced_analytics)
VALUES
    ('FREE', 'Free', 'Get started with basic features', 0.00, 1, 3, FALSE, FALSE, FALSE),
    ('STARTER', 'Starter', 'For independent filmmakers getting started', 99.00, 5, 10, TRUE, FALSE, FALSE),
    ('PRO', 'Pro', 'For studios managing multiple films', 299.00, 25, 50, TRUE, TRUE, TRUE),
    ('ENTERPRISE', 'Enterprise', 'Unlimited access for large studios', 999.00, NULL, NULL, TRUE, TRUE, TRUE);
