-- Create Rights Clearance table for AI-powered film rights analysis
CREATE TABLE rights_clearance (
    id SERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL,
    movie_title VARCHAR(255) NOT NULL,
    requested_by BIGINT NOT NULL,
    status VARCHAR(50) NOT NULL DEFAULT 'PENDING',
    overall_score INTEGER,
    risk_level VARCHAR(50),
    analysis_result TEXT,
    territories_analyzed TEXT,
    rights_types_checked TEXT,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    completed_at TIMESTAMP,
    FOREIGN KEY (movie_id) REFERENCES movie(id) ON DELETE CASCADE,
    CONSTRAINT status_check CHECK (status IN ('PENDING', 'ANALYZING', 'COMPLETED', 'FAILED')),
    CONSTRAINT risk_level_check CHECK (risk_level IS NULL OR risk_level IN ('LOW', 'MEDIUM', 'HIGH', 'CRITICAL')),
    CONSTRAINT score_check CHECK (overall_score IS NULL OR (overall_score >= 0 AND overall_score <= 100))
);

-- Create indexes for efficient queries
CREATE INDEX idx_rights_clearance_movie_id ON rights_clearance(movie_id);
CREATE INDEX idx_rights_clearance_requested_by ON rights_clearance(requested_by);
CREATE INDEX idx_rights_clearance_status ON rights_clearance(status);
CREATE INDEX idx_rights_clearance_created_at ON rights_clearance(created_at DESC);
CREATE INDEX idx_rights_clearance_completed_at ON rights_clearance(completed_at DESC);

-- Create composite index for common query: user's completed analyses
CREATE INDEX idx_rights_clearance_user_status ON rights_clearance(requested_by, status, completed_at DESC);
