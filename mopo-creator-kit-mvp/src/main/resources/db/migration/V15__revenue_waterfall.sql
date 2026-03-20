-- V15: Add Revenue Waterfall Transparency Tracker tables

-----------------------------------------------------------
-- Revenue Waterfall Analysis table
-----------------------------------------------------------
CREATE TABLE IF NOT EXISTS revenue_waterfall (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    total_revenue NUMERIC(19, 2) NOT NULL,
    producer_net NUMERIC(19, 2),
    roi NUMERIC(10, 2),
    waterfall_json TEXT,
    ai_insight TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_revenue_waterfall_movie_id ON revenue_waterfall(movie_id);
CREATE INDEX IF NOT EXISTS idx_revenue_waterfall_user_id ON revenue_waterfall(user_id);
CREATE INDEX IF NOT EXISTS idx_revenue_waterfall_created_at ON revenue_waterfall(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_revenue_waterfall_composite ON revenue_waterfall(movie_id, user_id, created_at DESC);
