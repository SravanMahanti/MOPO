-- V37: Live events (P1b) — scheduled streams, in-person events, premieres
-- MOPO announces the event and links out (or embeds the YouTube stream);
-- it never hosts the stream. After it ends, the producer pastes a replay
-- link, which becomes a MovieContent item on the movie page (P2).
CREATE TABLE IF NOT EXISTS live_event (
    id              BIGSERIAL PRIMARY KEY,
    movie_id        BIGINT REFERENCES movie(id),
    title           VARCHAR(255) NOT NULL,
    kind            VARCHAR(20) NOT NULL,
    platform        VARCHAR(20),
    url             VARCHAR(1000),
    venue           VARCHAR(500),
    scheduled_at    TIMESTAMP,
    status          VARCHAR(20) NOT NULL DEFAULT 'SCHEDULED',
    replay_url      VARCHAR(1000),
    created_by_id   BIGINT REFERENCES users(id),
    created_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_live_event_status ON live_event(status);
CREATE INDEX IF NOT EXISTS idx_live_event_movie ON live_event(movie_id);
CREATE INDEX IF NOT EXISTS idx_live_event_scheduled ON live_event(scheduled_at);
