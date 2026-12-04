-- V41: IMDb small additions — trivia, quotes, box office & awards,
-- spoiler flags, and helpful votes on reviews
-- movie_trivia / movie_quote: fan/producer-submitted, admin-approved
-- (approved=false until an admin approves). movie_box_office: one row
-- per movie, producer-entered (source PRODUCER); the TMDB fallback
-- reads the movie table, so no TMDB row is stored here.

CREATE TABLE IF NOT EXISTS movie_trivia (
    id              BIGSERIAL PRIMARY KEY,
    movie_id        BIGINT NOT NULL REFERENCES movie(id),
    fact            VARCHAR(1000) NOT NULL,
    submitted_by_id BIGINT REFERENCES users(id),
    approved        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_movie_trivia_movie ON movie_trivia(movie_id);

CREATE TABLE IF NOT EXISTS movie_quote (
    id              BIGSERIAL PRIMARY KEY,
    movie_id        BIGINT NOT NULL REFERENCES movie(id),
    quote           VARCHAR(1000) NOT NULL,
    character       VARCHAR(255),
    submitted_by_id BIGINT REFERENCES users(id),
    approved        BOOLEAN NOT NULL DEFAULT FALSE,
    created_at      TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_movie_quote_movie ON movie_quote(movie_id);

CREATE TABLE IF NOT EXISTS movie_box_office (
    id             BIGSERIAL PRIMARY KEY,
    movie_id       BIGINT NOT NULL UNIQUE REFERENCES movie(id),
    budget         NUMERIC(19, 2),
    opening_gross  NUMERIC(19, 2),
    worldwide_gross NUMERIC(19, 2),
    awards_line    VARCHAR(500),
    source         VARCHAR(20) NOT NULL DEFAULT 'PRODUCER',
    updated_at     TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS review_helpful_vote (
    id         BIGSERIAL PRIMARY KEY,
    review_id  BIGINT NOT NULL REFERENCES movie_review(id),
    user_id    BIGINT NOT NULL REFERENCES users(id),
    created_at TIMESTAMP DEFAULT NOW(),
    CONSTRAINT uq_review_helpful_vote UNIQUE (review_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_review_helpful_vote_review ON review_helpful_vote(review_id);

ALTER TABLE movie_review ADD COLUMN IF NOT EXISTS spoiler BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE fan_comment ADD COLUMN IF NOT EXISTS spoiler BOOLEAN NOT NULL DEFAULT FALSE;
