-- V20: B2C AI Features - Mood Journey & Scene Emotion Heatmap

-----------------------------------------------------------
-- mood_journey (AI mood journey recommendations)
-----------------------------------------------------------
CREATE TABLE mood_journey (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    mood_description VARCHAR(1000) NOT NULL,
    journey_json    TEXT,
    film_count      INTEGER NOT NULL DEFAULT 0,
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_mood_journey_user ON mood_journey(user_id);
CREATE INDEX idx_mood_journey_created_at ON mood_journey(created_at DESC);

-----------------------------------------------------------
-- scene_reaction (fan emotional reactions at timestamps)
-----------------------------------------------------------
CREATE TABLE scene_reaction (
    id              BIGSERIAL PRIMARY KEY,
    movie_id        BIGINT NOT NULL REFERENCES movie(id) ON DELETE CASCADE,
    user_id         BIGINT NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    timestamp_seconds INTEGER NOT NULL,
    emotion         VARCHAR(20) NOT NULL CHECK (emotion IN ('HAPPY', 'SAD', 'TENSE', 'EXCITED', 'BORED', 'SCARED')),
    created_at      TIMESTAMP NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_scene_reaction_movie ON scene_reaction(movie_id);
CREATE INDEX idx_scene_reaction_user ON scene_reaction(user_id);
CREATE INDEX idx_scene_reaction_movie_user ON scene_reaction(movie_id, user_id);
CREATE INDEX idx_scene_reaction_timestamp ON scene_reaction(timestamp_seconds);
