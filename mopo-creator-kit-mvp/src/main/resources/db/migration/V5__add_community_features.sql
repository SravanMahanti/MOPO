-- V5: Community features -- polls, discussions, fan theories, behind-the-scenes content

-----------------------------------------------------------
-- movie_poll (user-created polls, optionally linked to a movie)
-----------------------------------------------------------
CREATE TABLE movie_poll (
    id              BIGSERIAL PRIMARY KEY,
    creator_id      BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT REFERENCES movie(id),
    question        VARCHAR(500) NOT NULL,
    poll_type       VARCHAR(50) DEFAULT 'OPINION',
    is_active       BOOLEAN DEFAULT TRUE,
    ends_at         TIMESTAMP,
    created_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_movie_poll_creator ON movie_poll(creator_id);
CREATE INDEX idx_movie_poll_movie ON movie_poll(movie_id);
CREATE INDEX idx_movie_poll_active ON movie_poll(is_active, created_at DESC);

-----------------------------------------------------------
-- poll_option (choices within a poll)
-----------------------------------------------------------
CREATE TABLE poll_option (
    id              BIGSERIAL PRIMARY KEY,
    poll_id         BIGINT NOT NULL REFERENCES movie_poll(id) ON DELETE CASCADE,
    option_text     VARCHAR(300) NOT NULL,
    display_order   INTEGER DEFAULT 0
);

CREATE INDEX idx_poll_option_poll ON poll_option(poll_id);

-----------------------------------------------------------
-- poll_vote (one vote per user per poll)
-----------------------------------------------------------
CREATE TABLE poll_vote (
    id              BIGSERIAL PRIMARY KEY,
    poll_id         BIGINT NOT NULL REFERENCES movie_poll(id) ON DELETE CASCADE,
    option_id       BIGINT NOT NULL REFERENCES poll_option(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    voted_at        TIMESTAMP DEFAULT NOW(),
    UNIQUE (poll_id, user_id)
);

CREATE INDEX idx_poll_vote_poll ON poll_vote(poll_id);
CREATE INDEX idx_poll_vote_option ON poll_vote(option_id);
CREATE INDEX idx_poll_vote_user ON poll_vote(user_id);

-----------------------------------------------------------
-- discussion_thread (community discussions, optionally per movie)
-----------------------------------------------------------
CREATE TABLE discussion_thread (
    id              BIGSERIAL PRIMARY KEY,
    creator_id      BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT REFERENCES movie(id),
    title           VARCHAR(300) NOT NULL,
    body            TEXT NOT NULL,
    category        VARCHAR(50) DEFAULT 'GENERAL',
    is_pinned       BOOLEAN DEFAULT FALSE,
    is_locked       BOOLEAN DEFAULT FALSE,
    reply_count     INTEGER DEFAULT 0,
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_discussion_thread_creator ON discussion_thread(creator_id);
CREATE INDEX idx_discussion_thread_movie ON discussion_thread(movie_id);
CREATE INDEX idx_discussion_thread_category ON discussion_thread(category);

-----------------------------------------------------------
-- discussion_reply (replies within a discussion thread)
-----------------------------------------------------------
CREATE TABLE discussion_reply (
    id              BIGSERIAL PRIMARY KEY,
    thread_id       BIGINT NOT NULL REFERENCES discussion_thread(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    body            TEXT NOT NULL,
    created_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_discussion_reply_thread ON discussion_reply(thread_id);
CREATE INDEX idx_discussion_reply_user ON discussion_reply(user_id);

-----------------------------------------------------------
-- fan_theory (fan theories about movies)
-----------------------------------------------------------
CREATE TABLE fan_theory (
    id                  BIGSERIAL PRIMARY KEY,
    user_id             BIGINT NOT NULL REFERENCES users(id),
    movie_id            BIGINT NOT NULL REFERENCES movie(id),
    title               VARCHAR(300) NOT NULL,
    body                TEXT NOT NULL,
    spoiler_warning     BOOLEAN DEFAULT FALSE,
    like_count          INTEGER DEFAULT 0,
    created_at          TIMESTAMP DEFAULT NOW(),
    updated_at          TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_fan_theory_user ON fan_theory(user_id);
CREATE INDEX idx_fan_theory_movie ON fan_theory(movie_id);

-----------------------------------------------------------
-- fan_theory_like (one like per user per theory)
-----------------------------------------------------------
CREATE TABLE fan_theory_like (
    id              BIGSERIAL PRIMARY KEY,
    theory_id       BIGINT NOT NULL REFERENCES fan_theory(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    liked_at        TIMESTAMP DEFAULT NOW(),
    UNIQUE (theory_id, user_id)
);

CREATE INDEX idx_fan_theory_like_theory ON fan_theory_like(theory_id);
CREATE INDEX idx_fan_theory_like_user ON fan_theory_like(user_id);

-----------------------------------------------------------
-- behind_the_scenes (BTS content posted by studios for movies)
-----------------------------------------------------------
CREATE TABLE behind_the_scenes (
    id              BIGSERIAL PRIMARY KEY,
    movie_id        BIGINT NOT NULL REFERENCES movie(id),
    posted_by_id    BIGINT NOT NULL REFERENCES users(id),
    title           VARCHAR(300) NOT NULL,
    description     TEXT,
    content_type    VARCHAR(50) DEFAULT 'ARTICLE',
    content_url     VARCHAR(1000),
    thumbnail_url   VARCHAR(1000),
    is_exclusive    BOOLEAN DEFAULT FALSE,
    created_at      TIMESTAMP DEFAULT NOW()
);

CREATE INDEX idx_bts_movie ON behind_the_scenes(movie_id);
CREATE INDEX idx_bts_posted_by ON behind_the_scenes(posted_by_id);
