-- Watch Log table for tracking movies watched by users
CREATE TABLE watch_log (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    movie_id BIGINT NOT NULL,
    watched_at TIMESTAMP NOT NULL,
    runtime_minutes INTEGER
);

CREATE INDEX idx_watch_log_user_id ON watch_log(user_id);
CREATE INDEX idx_watch_log_movie_id ON watch_log(movie_id);
CREATE INDEX idx_watch_log_watched_at ON watch_log(watched_at);
