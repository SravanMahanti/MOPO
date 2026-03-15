-- V5: Campaign Engine -- interactive campaigns connecting studios (B2B) and fans (B2C)

-----------------------------------------------------------
-- campaign (studio-created campaigns with prizes)
-----------------------------------------------------------
CREATE TABLE campaign (
    id                       BIGSERIAL PRIMARY KEY,
    title                    VARCHAR(255) NOT NULL,
    description              VARCHAR(2000),
    image_url                VARCHAR(500),
    campaign_type            VARCHAR(50) NOT NULL,
    status                   VARCHAR(50) NOT NULL DEFAULT 'DRAFT',
    prize_description        VARCHAR(500),
    winner_selection_method  VARCHAR(50) NOT NULL DEFAULT 'RANDOM_DRAW',
    winner_count             INTEGER DEFAULT 1,
    max_entries              INTEGER,
    geo_restriction          VARCHAR(255),
    created_by               BIGINT NOT NULL REFERENCES users(id),
    movie_id                 BIGINT REFERENCES movie(id),
    start_date               TIMESTAMP,
    end_date                 TIMESTAMP,
    created_at               TIMESTAMP DEFAULT NOW(),
    updated_at               TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_campaign_status ON campaign(status);
CREATE INDEX idx_campaign_created_by ON campaign(created_by);
CREATE INDEX idx_campaign_movie ON campaign(movie_id);

-----------------------------------------------------------
-- campaign_entry_action (which actions fans can take to earn entries)
-----------------------------------------------------------
CREATE TABLE campaign_entry_action (
    id                BIGSERIAL PRIMARY KEY,
    campaign_id       BIGINT NOT NULL REFERENCES campaign(id) ON DELETE CASCADE,
    action_type       VARCHAR(50) NOT NULL,
    entries_awarded   INTEGER NOT NULL DEFAULT 1,
    enabled           BOOLEAN DEFAULT TRUE
);

CREATE INDEX idx_cea_campaign ON campaign_entry_action(campaign_id);

-----------------------------------------------------------
-- campaign_entry (fan participation records)
-----------------------------------------------------------
CREATE TABLE campaign_entry (
    id              BIGSERIAL PRIMARY KEY,
    campaign_id     BIGINT NOT NULL REFERENCES campaign(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    action_type     VARCHAR(50) NOT NULL,
    entries_earned  INTEGER NOT NULL DEFAULT 1,
    entered_at      TIMESTAMP DEFAULT NOW(),
    UNIQUE (campaign_id, user_id, action_type)
);

CREATE INDEX idx_ce_campaign ON campaign_entry(campaign_id);
CREATE INDEX idx_ce_user ON campaign_entry(user_id);
CREATE INDEX idx_ce_campaign_user ON campaign_entry(campaign_id, user_id);

-----------------------------------------------------------
-- campaign_winner (selected winners for a campaign)
-----------------------------------------------------------
CREATE TABLE campaign_winner (
    id              BIGSERIAL PRIMARY KEY,
    campaign_id     BIGINT NOT NULL REFERENCES campaign(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    total_entries   INTEGER,
    rank            INTEGER,
    selected_at     TIMESTAMP DEFAULT NOW(),
    UNIQUE (campaign_id, user_id)
);

CREATE INDEX idx_cw_campaign ON campaign_winner(campaign_id);
CREATE INDEX idx_cw_user ON campaign_winner(user_id);
