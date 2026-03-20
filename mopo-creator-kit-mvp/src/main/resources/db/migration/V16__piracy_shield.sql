-- V16: Add Piracy Shield Protection tables

-----------------------------------------------------------
-- Piracy Shield Report table
-----------------------------------------------------------
CREATE TABLE IF NOT EXISTS piracy_shield_report (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    risk_score INTEGER NOT NULL,
    risk_level VARCHAR(50) NOT NULL,
    report_json TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Indexes for performance
CREATE INDEX IF NOT EXISTS idx_piracy_shield_movie_id ON piracy_shield_report(movie_id);
CREATE INDEX IF NOT EXISTS idx_piracy_shield_user_id ON piracy_shield_report(user_id);
CREATE INDEX IF NOT EXISTS idx_piracy_shield_risk_level ON piracy_shield_report(risk_level);
CREATE INDEX IF NOT EXISTS idx_piracy_shield_created_at ON piracy_shield_report(created_at DESC);
CREATE INDEX IF NOT EXISTS idx_piracy_shield_composite ON piracy_shield_report(movie_id, user_id, created_at DESC);
