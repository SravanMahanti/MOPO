-- V48: Studio buzz analytics MVP (YouTube-first + curated X embeds + GDELT).
--
-- Design: research report studio-buzz-analytics-research-2026-12-11.md.
-- Raw comment text (buzz_comment_sample) is retention-bound: YouTube
-- policy requires 30-day refresh/delete of comment text; derived
-- aggregates/classifications live in separate tables so the purge
-- (RetentionPurgeService) never cascades. Long aggregate retention is
-- gated on YouTube derived-metrics amendment acceptance.
-- Every ingested row carries source lineage: api_method, fetched_at,
-- quota_cost, retention_class. Snapshots are append-only (velocity
-- cannot be backfilled). Optional pgvector column on comment samples
-- is GUARDED exactly like V46: never fail the deploy if absent.
-- Additive only; rollback = drop the buzz_* tables.

CREATE TABLE IF NOT EXISTS buzz_tracked_movie (
    id BIGSERIAL PRIMARY KEY,
    movie_id BIGINT,
    title_en VARCHAR(255) NOT NULL,
    title_te VARCHAR(255),
    hero_name VARCHAR(255),
    heroine_name VARCHAR(255),
    director_name VARCHAR(255),
    hashtags_csv VARCHAR(1000),
    misspellings_csv VARCHAR(1000),
    release_date DATE,
    owner_user_id BIGINT,
    active BOOLEAN NOT NULL,
    tracking_phase VARCHAR(32) NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_query (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    query_text VARCHAR(500) NOT NULL,
    query_kind VARCHAR(32) NOT NULL,
    active BOOLEAN NOT NULL,
    last_run_at TIMESTAMP,
    last_result_count INTEGER,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_source_channel (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    youtube_channel_id VARCHAR(64) NOT NULL,
    channel_title VARCHAR(255),
    subscriber_count BIGINT,
    seeded BOOLEAN NOT NULL,
    api_method VARCHAR(64),
    fetched_at TIMESTAMP,
    quota_cost INTEGER,
    retention_class VARCHAR(32),
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_source_video (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    source_channel_id BIGINT REFERENCES buzz_source_channel(id),
    youtube_video_id VARCHAR(32) NOT NULL,
    youtube_channel_id VARCHAR(64),
    title VARCHAR(500),
    description VARCHAR(4000),
    channel_title VARCHAR(255),
    published_at TIMESTAMP,
    video_kind VARCHAR(32),
    relevance_status VARCHAR(16) NOT NULL,
    relevance_score DOUBLE PRECISION,
    relevance_reason VARCHAR(500),
    discovered_via_query_id BIGINT REFERENCES buzz_query(id),
    api_method VARCHAR(64),
    fetched_at TIMESTAMP,
    quota_cost INTEGER,
    retention_class VARCHAR(32),
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_video_snapshot (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    source_video_id BIGINT NOT NULL REFERENCES buzz_source_video(id),
    captured_at TIMESTAMP NOT NULL,
    view_count BIGINT,
    like_count BIGINT,
    comment_count BIGINT,
    api_method VARCHAR(64),
    fetched_at TIMESTAMP,
    quota_cost INTEGER,
    retention_class VARCHAR(32),
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_comment_sample (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    source_video_id BIGINT NOT NULL REFERENCES buzz_source_video(id),
    youtube_comment_id VARCHAR(128) NOT NULL,
    author_display_name VARCHAR(255),
    text_content VARCHAR(4000),
    like_count BIGINT,
    published_at TIMESTAMP,
    sample_order VARCHAR(16),
    text_hash VARCHAR(64),
    is_duplicate BOOLEAN NOT NULL,
    retention_expires_at TIMESTAMP NOT NULL,
    text_purged BOOLEAN NOT NULL,
    api_method VARCHAR(64),
    fetched_at TIMESTAMP NOT NULL,
    quota_cost INTEGER,
    retention_class VARCHAR(32) NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_comment_classification (
    id BIGSERIAL PRIMARY KEY,
    comment_sample_id BIGINT NOT NULL REFERENCES buzz_comment_sample(id),
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    sentiment VARCHAR(16) NOT NULL,
    intensity DOUBLE PRECISION,
    aspects_csv VARCHAR(500),
    aspect_sentiments_json VARCHAR(2000),
    intent VARCHAR(16),
    sarcasm BOOLEAN NOT NULL,
    fan_war BOOLEAN NOT NULL,
    spoiler BOOLEAN NOT NULL,
    abuse BOOLEAN NOT NULL,
    relevance VARCHAR(16),
    language VARCHAR(32),
    confidence DOUBLE PRECISION,
    model_name VARCHAR(128) NOT NULL,
    prompt_version VARCHAR(32) NOT NULL,
    classifier_kind VARCHAR(16) NOT NULL,
    notes VARCHAR(500),
    classified_at TIMESTAMP NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_topic_cluster (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    label VARCHAR(255) NOT NULL,
    aspect VARCHAR(32),
    comment_count INTEGER NOT NULL,
    positive_count INTEGER NOT NULL,
    negative_count INTEGER NOT NULL,
    window_start TIMESTAMP,
    window_end TIMESTAMP,
    model_name VARCHAR(128),
    prompt_version VARCHAR(32),
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_daily_agg (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    agg_date DATE NOT NULL,
    sample_n INTEGER NOT NULL,
    positive_count INTEGER NOT NULL,
    negative_count INTEGER NOT NULL,
    neutral_count INTEGER NOT NULL,
    uncertain_count INTEGER NOT NULL,
    fan_war_count INTEGER NOT NULL,
    spoiler_count INTEGER NOT NULL,
    duplication_rate DOUBLE PRECISION,
    total_views BIGINT,
    views_per_hour DOUBLE PRECISION,
    video_count INTEGER NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_alert (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    alert_type VARCHAR(48) NOT NULL,
    severity VARCHAR(16) NOT NULL,
    title VARCHAR(255) NOT NULL,
    detail VARCHAR(2000),
    metric_value DOUBLE PRECISION,
    threshold_value DOUBLE PRECISION,
    acknowledged BOOLEAN NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_brief (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    brief_date DATE NOT NULL,
    headline VARCHAR(500),
    body VARCHAR(8000),
    sample_n INTEGER NOT NULL,
    generated_by VARCHAR(32) NOT NULL,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);

CREATE TABLE IF NOT EXISTS buzz_curated_embed (
    id BIGSERIAL PRIMARY KEY,
    tracked_movie_id BIGINT NOT NULL REFERENCES buzz_tracked_movie(id),
    post_url VARCHAR(500) NOT NULL,
    status_id VARCHAR(32) NOT NULL,
    author_name VARCHAR(255),
    author_url VARCHAR(500),
    embed_html VARCHAR(8000),
    label VARCHAR(64) NOT NULL,
    status VARCHAR(16) NOT NULL,
    added_by_user_id BIGINT,
    last_validated_at TIMESTAMP,
    created_at TIMESTAMP DEFAULT NOW(),
    updated_at TIMESTAMP DEFAULT NOW()
);


CREATE UNIQUE INDEX IF NOT EXISTS uq_buzz_video_movie_yt ON buzz_source_video(tracked_movie_id, youtube_video_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_buzz_channel_movie_yt ON buzz_source_channel(tracked_movie_id, youtube_channel_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_buzz_comment_yt ON buzz_comment_sample(youtube_comment_id);
CREATE UNIQUE INDEX IF NOT EXISTS uq_buzz_daily_agg_movie_date ON buzz_daily_agg(tracked_movie_id, agg_date);
CREATE UNIQUE INDEX IF NOT EXISTS uq_buzz_embed_movie_status ON buzz_curated_embed(tracked_movie_id, status_id);
CREATE INDEX IF NOT EXISTS idx_buzz_query_movie ON buzz_query(tracked_movie_id, active);
CREATE INDEX IF NOT EXISTS idx_buzz_video_movie_pub ON buzz_source_video(tracked_movie_id, published_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_snapshot_movie_time ON buzz_video_snapshot(tracked_movie_id, captured_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_snapshot_video_time ON buzz_video_snapshot(source_video_id, captured_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_comment_movie_fetched ON buzz_comment_sample(tracked_movie_id, fetched_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_comment_retention ON buzz_comment_sample(retention_expires_at) WHERE text_purged = FALSE;
CREATE INDEX IF NOT EXISTS idx_buzz_comment_hash ON buzz_comment_sample(tracked_movie_id, text_hash);
CREATE INDEX IF NOT EXISTS idx_buzz_class_movie_time ON buzz_comment_classification(tracked_movie_id, classified_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_class_sample ON buzz_comment_classification(comment_sample_id);
CREATE INDEX IF NOT EXISTS idx_buzz_topic_movie ON buzz_topic_cluster(tracked_movie_id, comment_count DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_alert_movie_time ON buzz_alert(tracked_movie_id, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_brief_movie_date ON buzz_brief(tracked_movie_id, brief_date DESC);
CREATE INDEX IF NOT EXISTS idx_buzz_embed_movie_status ON buzz_curated_embed(tracked_movie_id, status);

-- Optional guarded pgvector embedding for topic clustering / near-dupe
-- collapse (same safety contract as V46: never fail the deploy).
DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM pg_extension WHERE extname = 'vector')
       AND NOT EXISTS (SELECT 1 FROM information_schema.columns
                       WHERE table_name = 'buzz_comment_sample'
                         AND column_name = 'embedding_vector') THEN
        EXECUTE 'ALTER TABLE buzz_comment_sample ADD COLUMN embedding_vector vector(768)';
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'Could not add buzz_comment_sample.embedding_vector (%); continuing without it.', SQLERRM;
END $$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM information_schema.columns
               WHERE table_name = 'buzz_comment_sample'
                 AND column_name = 'embedding_vector') THEN
        EXECUTE 'CREATE INDEX IF NOT EXISTS idx_buzz_comment_embedding_hnsw '
             || 'ON buzz_comment_sample USING hnsw (embedding_vector vector_cosine_ops)';
    END IF;
EXCEPTION WHEN OTHERS THEN
    RAISE NOTICE 'Could not create buzz comment HNSW index (%); continuing.', SQLERRM;
END $$;
