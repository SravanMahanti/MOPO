-- V3: Add AI clip suggestions for smart supercuts and fan engagement tables for B2C personalization

-----------------------------------------------------------
-- clip_suggestion (AI-powered clip segment recommendations)
-----------------------------------------------------------
CREATE TABLE clip_suggestion (
    id                   BIGSERIAL PRIMARY KEY,
    source_video_url     VARCHAR(500),
    start_time_seconds   INTEGER NOT NULL,
    end_time_seconds     INTEGER NOT NULL,
    duration_seconds     INTEGER NOT NULL,
    title                VARCHAR(255),
    description          VARCHAR(2000),
    transcript           TEXT,
    confidence_score     DOUBLE PRECISION,
    clip_type            VARCHAR(50),
    promotion_id         BIGINT REFERENCES promotion(id),
    suggested_at         TIMESTAMP DEFAULT NOW()
);

-----------------------------------------------------------
-- fan_favorite (movies a fan has favorited)
-----------------------------------------------------------
CREATE TABLE fan_favorite (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT NOT NULL REFERENCES movie(id),
    favorited_at    TIMESTAMP DEFAULT NOW(),
    UNIQUE (user_id, movie_id)
);

CREATE INDEX idx_fan_favorite_user ON fan_favorite(user_id);

-----------------------------------------------------------
-- fan_watchlist (movies a fan wants to watch)
-----------------------------------------------------------
CREATE TABLE fan_watchlist (
    id          BIGSERIAL PRIMARY KEY,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    movie_id    BIGINT NOT NULL REFERENCES movie(id),
    added_at    TIMESTAMP DEFAULT NOW(),
    UNIQUE (user_id, movie_id)
);

CREATE INDEX idx_fan_watchlist_user ON fan_watchlist(user_id);

-----------------------------------------------------------
-- fan_activity (tracks fan interactions for recommendations)
-----------------------------------------------------------
CREATE TABLE fan_activity (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT REFERENCES movie(id),
    promotion_id    BIGINT REFERENCES promotion(id),
    activity_type   VARCHAR(50) NOT NULL,
    activity_at     TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_fan_activity_user ON fan_activity(user_id);
CREATE INDEX idx_fan_activity_type ON fan_activity(activity_type);
