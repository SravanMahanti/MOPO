-- V17: Marketing brief storage (PostgreSQL)

CREATE TABLE IF NOT EXISTS marketing_brief (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    budget NUMERIC(15, 2),
    target_regions VARCHAR(500),
    release_date VARCHAR(50),
    distribution_type VARCHAR(50),
    brief_json TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_marketing_brief_movie_id ON marketing_brief(movie_id);
CREATE INDEX IF NOT EXISTS idx_marketing_brief_user_id ON marketing_brief(user_id);
CREATE INDEX IF NOT EXISTS idx_marketing_brief_created_at ON marketing_brief(created_at);
