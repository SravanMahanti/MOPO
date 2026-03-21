-- Movie list tables for curated collections
CREATE TABLE movie_list (
    id BIGSERIAL PRIMARY KEY,
    user_id BIGINT NOT NULL,
    title VARCHAR(255) NOT NULL,
    description VARCHAR(2000),
    is_public BOOLEAN NOT NULL DEFAULT false,
    cover_image_url VARCHAR(500),
    like_count BIGINT NOT NULL DEFAULT 0,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP
);

CREATE TABLE movie_list_item (
    id BIGSERIAL PRIMARY KEY,
    list_id BIGINT NOT NULL,
    movie_id BIGINT NOT NULL,
    position INTEGER NOT NULL,
    note VARCHAR(500),
    FOREIGN KEY (list_id) REFERENCES movie_list(id) ON DELETE CASCADE
);

CREATE TABLE movie_list_like (
    id BIGSERIAL PRIMARY KEY,
    list_id BIGINT NOT NULL,
    user_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE(list_id, user_id),
    FOREIGN KEY (list_id) REFERENCES movie_list(id) ON DELETE CASCADE
);

CREATE INDEX idx_movie_list_user_id ON movie_list(user_id);
CREATE INDEX idx_movie_list_is_public ON movie_list(is_public);
CREATE INDEX idx_movie_list_like_count ON movie_list(like_count);
CREATE INDEX idx_movie_list_item_list_id ON movie_list_item(list_id);
CREATE INDEX idx_movie_list_item_movie_id ON movie_list_item(movie_id);
CREATE INDEX idx_movie_list_like_list_id ON movie_list_like(list_id);
CREATE INDEX idx_movie_list_like_user_id ON movie_list_like(user_id);
