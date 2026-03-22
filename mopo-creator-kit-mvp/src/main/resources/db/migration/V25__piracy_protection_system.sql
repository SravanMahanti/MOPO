-- DMCA Authorization table for managing copyright holder authorizations
CREATE TABLE dmca_authorization (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    movie_id BIGINT,
    movie_title VARCHAR(500),
    copyright_owner_name VARCHAR(500) NOT NULL,
    copyright_owner_email VARCHAR(255) NOT NULL,
    copyright_registration_number VARCHAR(100),
    authorized_agent_name VARCHAR(255) DEFAULT 'MOPO Platform',
    authorization_date TIMESTAMP NOT NULL DEFAULT NOW(),
    expiration_date TIMESTAMP,
    is_active BOOLEAN DEFAULT TRUE,
    digital_signature TEXT NOT NULL,
    ip_address VARCHAR(50),
    status VARCHAR(20) DEFAULT 'ACTIVE',
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_dmca_auth_user ON dmca_authorization(user_id);
CREATE INDEX idx_dmca_auth_movie ON dmca_authorization(movie_id);
CREATE INDEX idx_dmca_auth_active ON dmca_authorization(user_id, is_active);
CREATE INDEX idx_dmca_auth_status ON dmca_authorization(status);

-- DMCA Takedown Notice table for tracking DMCA takedown submissions
CREATE TABLE dmca_takedown_notice (
    id BIGSERIAL PRIMARY KEY,
    authorization_id BIGINT REFERENCES dmca_authorization(id),
    user_id BIGINT NOT NULL,
    movie_id BIGINT NOT NULL,
    movie_title VARCHAR(500),
    infringing_url TEXT NOT NULL,
    hosting_provider VARCHAR(255),
    hosting_provider_email VARCHAR(255),
    platform VARCHAR(100),
    notice_type VARCHAR(30) NOT NULL DEFAULT 'DMCA_USA',
    status VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    notice_text TEXT,
    sent_at TIMESTAMP,
    acknowledged_at TIMESTAMP,
    removed_at TIMESTAMP,
    response_text TEXT,
    google_request_id VARCHAR(100),
    retry_count INT DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT NOW(),
    updated_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_takedown_user ON dmca_takedown_notice(user_id);
CREATE INDEX idx_takedown_movie ON dmca_takedown_notice(movie_id);
CREATE INDEX idx_takedown_status ON dmca_takedown_notice(status);
CREATE INDEX idx_takedown_user_movie ON dmca_takedown_notice(user_id, movie_id);
CREATE INDEX idx_takedown_auth ON dmca_takedown_notice(authorization_id);
CREATE INDEX idx_takedown_created ON dmca_takedown_notice(created_at DESC);

-- Content fingerprint table for video fingerprinting and piracy detection
CREATE TABLE content_fingerprint (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT NOT NULL,
    fingerprint_hash VARCHAR(256) NOT NULL,
    fingerprint_type VARCHAR(50) DEFAULT 'TITLE_HASH',
    created_at TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_fingerprint_movie ON content_fingerprint(movie_id);
CREATE INDEX idx_fingerprint_hash ON content_fingerprint(fingerprint_hash);
CREATE INDEX idx_fingerprint_movie_hash ON content_fingerprint(movie_id, fingerprint_hash);
