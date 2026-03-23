-- V26: Studio Bridge & Fan Signals — Two-way communication between studios and fans
-- Part of MOPO's unique cross-portal feature set

CREATE TABLE IF NOT EXISTS studio_bridge_posts (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL REFERENCES movie(id),
    studio_user_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(200) NOT NULL,
    content TEXT,
    post_type VARCHAR(50) NOT NULL DEFAULT 'ANNOUNCEMENT',
    media_url VARCHAR(500),
    is_exclusive BOOLEAN DEFAULT FALSE,
    likes_count INTEGER DEFAULT 0,
    comments_count INTEGER DEFAULT 0,
    views_count INTEGER DEFAULT 0,
    is_pinned BOOLEAN DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS fan_signals (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL REFERENCES users(id),
    movie_id BIGINT NOT NULL REFERENCES movie(id),
    signal_type VARCHAR(50) NOT NULL,
    message VARCHAR(500),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(user_id, movie_id, signal_type)
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_studio_bridge_movie ON studio_bridge_posts(movie_id);
CREATE INDEX IF NOT EXISTS idx_studio_bridge_user ON studio_bridge_posts(studio_user_id);
CREATE INDEX IF NOT EXISTS idx_studio_bridge_type ON studio_bridge_posts(post_type);
CREATE INDEX IF NOT EXISTS idx_fan_signals_movie ON fan_signals(movie_id);
CREATE INDEX IF NOT EXISTS idx_fan_signals_user ON fan_signals(user_id);
CREATE INDEX IF NOT EXISTS idx_fan_signals_type ON fan_signals(movie_id, signal_type);
