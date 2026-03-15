-- V4: Social features -- fan reviews, comments, and follow system

-----------------------------------------------------------
-- movie_review (fan star ratings + text reviews for movies)
-----------------------------------------------------------
CREATE TABLE movie_review (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT NOT NULL REFERENCES movie(id),
    rating          INTEGER NOT NULL CHECK (rating >= 1 AND rating <= 10),
    review_text     VARCHAR(2000),
    created_at      TIMESTAMP DEFAULT NOW(),
    updated_at      TIMESTAMP DEFAULT NOW(),
    UNIQUE (user_id, movie_id)
);

CREATE INDEX idx_movie_review_movie ON movie_review(movie_id);
CREATE INDEX idx_movie_review_user ON movie_review(user_id);

-----------------------------------------------------------
-- fan_comment (comments on movies or promotions)
-----------------------------------------------------------
CREATE TABLE fan_comment (
    id              BIGSERIAL PRIMARY KEY,
    user_id         BIGINT NOT NULL REFERENCES users(id),
    movie_id        BIGINT REFERENCES movie(id),
    promotion_id    BIGINT REFERENCES promotion(id),
    comment_text    VARCHAR(1000) NOT NULL,
    created_at      TIMESTAMP DEFAULT NOW(),
    CONSTRAINT chk_comment_target CHECK (
        (movie_id IS NOT NULL AND promotion_id IS NULL) OR
        (movie_id IS NULL AND promotion_id IS NOT NULL)
    )
);

CREATE INDEX idx_fan_comment_movie ON fan_comment(movie_id);
CREATE INDEX idx_fan_comment_promotion ON fan_comment(promotion_id);
CREATE INDEX idx_fan_comment_user ON fan_comment(user_id);

-----------------------------------------------------------
-- fan_follow (follower/following relationships)
-----------------------------------------------------------
CREATE TABLE fan_follow (
    id              BIGSERIAL PRIMARY KEY,
    follower_id     BIGINT NOT NULL REFERENCES users(id),
    following_id    BIGINT NOT NULL REFERENCES users(id),
    followed_at     TIMESTAMP DEFAULT NOW(),
    UNIQUE (follower_id, following_id),
    CONSTRAINT chk_no_self_follow CHECK (follower_id <> following_id)
);

CREATE INDEX idx_fan_follow_follower ON fan_follow(follower_id);
CREATE INDEX idx_fan_follow_following ON fan_follow(following_id);

-----------------------------------------------------------
-- Add bio and avatar_url to users for fan profiles
-----------------------------------------------------------
ALTER TABLE users ADD COLUMN bio VARCHAR(500);
ALTER TABLE users ADD COLUMN avatar_url VARCHAR(500);
ALTER TABLE users ADD COLUMN favorite_genres VARCHAR(500);
