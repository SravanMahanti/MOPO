-- V35: PiracyWatch v1 (Phase 2, piracy monitoring)
-- A B2B user registers a film to watch (watched_film + alternate titles),
-- configures where to look (monitored_source: web search + public Telegram
-- channels), and findings (leak_finding) + one alert per high-confidence
-- finding (piracy_alert) are recorded. Findings are deduplicated by
-- normalised URL per film (unique index below); the service normalises
-- URLs (lower-case, no trailing slash) before insert.
-- Note: Telegram channels are stored only in v1 — no Telegram credential
-- exists, so nothing reads them yet (see PublicTelegramChannelWatcher).

CREATE TABLE IF NOT EXISTS watched_film (
    id BIGSERIAL PRIMARY KEY,
    owner_id BIGINT NOT NULL REFERENCES users(id),
    title VARCHAR(500) NOT NULL,
    language VARCHAR(50),
    release_date DATE,
    runtime_minutes INTEGER,
    tmdb_id INTEGER,
    imdb_id VARCHAR(30),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    last_checked_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS watched_film_alt_title (
    film_id BIGINT NOT NULL REFERENCES watched_film(id) ON DELETE CASCADE,
    alt_title VARCHAR(500) NOT NULL
);

CREATE TABLE IF NOT EXISTS monitored_source (
    id BIGSERIAL PRIMARY KEY,
    film_id BIGINT NOT NULL REFERENCES watched_film(id) ON DELETE CASCADE,
    source_type VARCHAR(30) NOT NULL,
    identifier VARCHAR(1000) NOT NULL,
    enabled BOOLEAN NOT NULL DEFAULT TRUE,
    last_checked_at TIMESTAMP,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS leak_finding (
    id BIGSERIAL PRIMARY KEY,
    film_id BIGINT NOT NULL REFERENCES watched_film(id) ON DELETE CASCADE,
    source VARCHAR(30) NOT NULL,
    source_url VARCHAR(2000) NOT NULL,
    source_name VARCHAR(255),
    title VARCHAR(1000),
    snippet VARCHAR(2000),
    confidence DOUBLE PRECISION,
    status VARCHAR(30) NOT NULL DEFAULT 'NEW',
    detected_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reviewed_at TIMESTAMP
);

CREATE TABLE IF NOT EXISTS piracy_alert (
    id BIGSERIAL PRIMARY KEY,
    finding_id BIGINT NOT NULL UNIQUE REFERENCES leak_finding(id) ON DELETE CASCADE,
    user_id BIGINT NOT NULL REFERENCES users(id),
    channel VARCHAR(30) NOT NULL,
    message VARCHAR(1000),
    sent_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX IF NOT EXISTS idx_watched_film_owner ON watched_film(owner_id);
CREATE INDEX IF NOT EXISTS idx_monitored_source_film ON monitored_source(film_id);
CREATE INDEX IF NOT EXISTS idx_leak_finding_film ON leak_finding(film_id, detected_at);
CREATE UNIQUE INDEX IF NOT EXISTS idx_leak_finding_film_url ON leak_finding(film_id, source_url);
CREATE INDEX IF NOT EXISTS idx_piracy_alert_user ON piracy_alert(user_id, sent_at);
