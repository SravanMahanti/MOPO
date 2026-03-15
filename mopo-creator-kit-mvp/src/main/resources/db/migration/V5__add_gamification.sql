-- V5: Gamification -- badges, points, rewards, leaderboards

-----------------------------------------------------------
-- fan_badge (badges earned by fans for achievements)
-----------------------------------------------------------
CREATE TABLE fan_badge (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    badge_type      VARCHAR(50) NOT NULL,
    badge_name      VARCHAR(100) NOT NULL,
    badge_description VARCHAR(500),
    badge_icon      VARCHAR(50),
    earned_at       TIMESTAMP DEFAULT NOW(),
    UNIQUE (user_id, badge_type)
);

CREATE INDEX idx_fan_badge_user ON fan_badge(user_id);

-----------------------------------------------------------
-- fan_points_ledger (every point transaction for audit)
-----------------------------------------------------------
CREATE TABLE fan_points_ledger (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    points          INTEGER NOT NULL,
    reason          VARCHAR(100) NOT NULL,
    activity_type   VARCHAR(50) NOT NULL,
    reference_id    BIGINT,
    created_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_fan_points_ledger_user ON fan_points_ledger(user_id);

-----------------------------------------------------------
-- fan_reward (available rewards fans can redeem)
-----------------------------------------------------------
CREATE TABLE fan_reward (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(100) NOT NULL,
    description     VARCHAR(500),
    icon            VARCHAR(50),
    points_cost     INTEGER NOT NULL,
    reward_type     VARCHAR(50) NOT NULL,
    active          BOOLEAN DEFAULT TRUE
);

-----------------------------------------------------------
-- fan_reward_redemption (rewards claimed by fans)
-----------------------------------------------------------
CREATE TABLE fan_reward_redemption (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    reward_id       BIGINT NOT NULL REFERENCES fan_reward(id),
    points_spent    INTEGER NOT NULL,
    redeemed_at     TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_fan_reward_redemption_user ON fan_reward_redemption(user_id);

-----------------------------------------------------------
-- Add gamification columns to users
-----------------------------------------------------------
ALTER TABLE users ADD COLUMN total_points INTEGER DEFAULT 0;
ALTER TABLE users ADD COLUMN fan_level VARCHAR(50) DEFAULT 'Newcomer';
ALTER TABLE users ADD COLUMN login_streak INTEGER DEFAULT 0;
ALTER TABLE users ADD COLUMN last_login_date DATE;
