-- V38: Verified actors (P1c) + MovieContent table (P2, needed by actor-post)
-- users.verified: set only by ADMIN after manual verification (live check
-- from the actor's public account + TMDB cast match). The movie_content
-- table ships here because the actor magic-link POST creates MovieContent
-- items; the P2 read/write controllers land in the next batch (no new
-- migration needed for them).
ALTER TABLE users ADD COLUMN IF NOT EXISTS verified BOOLEAN NOT NULL DEFAULT FALSE;

CREATE TABLE IF NOT EXISTS actor_magic_link (
    id          BIGSERIAL PRIMARY KEY,
    token       VARCHAR(64) NOT NULL UNIQUE,
    user_id     BIGINT NOT NULL REFERENCES users(id),
    expires_at  TIMESTAMP NOT NULL,
    used        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at  TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_actor_magic_link_token ON actor_magic_link(token);

CREATE TABLE IF NOT EXISTS movie_content (
    id               BIGSERIAL PRIMARY KEY,
    movie_id         BIGINT NOT NULL REFERENCES movie(id),
    type             VARCHAR(30) NOT NULL,
    platform         VARCHAR(20) NOT NULL,
    title            VARCHAR(255) NOT NULL,
    url              VARCHAR(1000) NOT NULL,
    source           VARCHAR(500),
    duration_seconds INTEGER,
    added_by_id      BIGINT REFERENCES users(id),
    verified_actor   BOOLEAN NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_movie_content_movie ON movie_content(movie_id);
