-- V1: Initial schema for MOPO Creator Kit
-- Migrated from H2 in-memory to PostgreSQL with Flyway

-----------------------------------------------------------
-- users
-----------------------------------------------------------
CREATE TABLE users (
    id          BIGSERIAL PRIMARY KEY,
    name        VARCHAR(255),
    email       VARCHAR(255),
    password    VARCHAR(255),
    role        VARCHAR(50),
    company_name VARCHAR(255)
);

CREATE UNIQUE INDEX idx_users_email ON users (email);

-----------------------------------------------------------
-- promotion
-----------------------------------------------------------
CREATE TABLE promotion (
    id          BIGSERIAL PRIMARY KEY,
    title       VARCHAR(255),
    description VARCHAR(255),
    image_url   VARCHAR(255),
    video_url   VARCHAR(255)
);

-----------------------------------------------------------
-- movie
-----------------------------------------------------------
CREATE TABLE movie (
    id               BIGSERIAL PRIMARY KEY,
    title            VARCHAR(255),
    description      VARCHAR(2000),
    poster_url       VARCHAR(255),
    trailer_url      VARCHAR(255),
    genre            VARCHAR(255),
    language         VARCHAR(255),
    director         VARCHAR(255),
    producer         VARCHAR(255),
    movie_cast       VARCHAR(1000),
    release_date     DATE,
    runtime_minutes  INTEGER,
    certification    VARCHAR(255),
    budget           NUMERIC(19,2),
    banner_url       VARCHAR(255)
);

-----------------------------------------------------------
-- theatre
-----------------------------------------------------------
CREATE TABLE theatre (
    id              BIGSERIAL PRIMARY KEY,
    name            VARCHAR(255),
    location        VARCHAR(255),
    city            VARCHAR(255),
    state           VARCHAR(255),
    country         VARCHAR(255),
    pincode         VARCHAR(255),
    total_screens   INTEGER,
    total_seats     INTEGER,
    contact_email   VARCHAR(500),
    contact_phone   VARCHAR(255),
    owner_name      VARCHAR(255),
    is_active       BOOLEAN
);

-----------------------------------------------------------
-- ticket_sales
-----------------------------------------------------------
CREATE TABLE ticket_sales (
    id                    BIGSERIAL PRIMARY KEY,
    movie_id              BIGINT REFERENCES movie(id),
    theatre_id            BIGINT REFERENCES theatre(id),
    sales_date            DATE,
    regular_tickets       INTEGER,
    premium_tickets       INTEGER,
    vip_tickets           INTEGER,
    child_tickets         INTEGER,
    senior_tickets        INTEGER,
    regular_revenue       NUMERIC(19,2),
    premium_revenue       NUMERIC(19,2),
    vip_revenue           NUMERIC(19,2),
    child_revenue         NUMERIC(19,2),
    senior_revenue        NUMERIC(19,2),
    total_tickets         INTEGER,
    gross_revenue         NUMERIC(19,2),
    net_revenue           NUMERIC(19,2),
    number_of_shows       INTEGER,
    occupancy_percentage  DOUBLE PRECISION,
    reported_at           TIMESTAMP
);

-----------------------------------------------------------
-- movie_rating
-----------------------------------------------------------
CREATE TABLE movie_rating (
    id                BIGSERIAL PRIMARY KEY,
    movie_id          BIGINT REFERENCES movie(id),
    source            VARCHAR(255),
    source_url        VARCHAR(255),
    rating            DOUBLE PRECISION,
    original_rating   VARCHAR(255),
    total_reviews     INTEGER,
    total_ratings     INTEGER,
    summary           VARCHAR(2000),
    sentiment         VARCHAR(255),
    is_trending       BOOLEAN,
    trending_rank     INTEGER,
    social_mentions   BIGINT,
    social_sentiment  VARCHAR(255),
    fetched_at        TIMESTAMP,
    last_updated_at   TIMESTAMP
);

-----------------------------------------------------------
-- piracy_report
-----------------------------------------------------------
CREATE TABLE piracy_report (
    id                    BIGSERIAL PRIMARY KEY,
    movie_id              BIGINT REFERENCES movie(id),
    search_query          VARCHAR(255),
    website_url           VARCHAR(255),
    website_name          VARCHAR(255),
    page_title            VARCHAR(255),
    description           VARCHAR(2000),
    content_type          VARCHAR(255),
    detection_source      VARCHAR(255),
    risk_level            VARCHAR(255),
    detected_at           TIMESTAMP,
    is_active             BOOLEAN,
    last_checked_at       TIMESTAMP,
    report_batch_id       VARCHAR(255),
    ai_confidence_score   DOUBLE PRECISION,
    ai_analysis_summary   VARCHAR(1000)
);

-----------------------------------------------------------
-- supercut
-----------------------------------------------------------
CREATE TABLE supercut (
    id                   BIGSERIAL PRIMARY KEY,
    title                VARCHAR(255),
    source_video_url     VARCHAR(255),
    processed_video_url  VARCHAR(255),
    start_time_seconds   INTEGER,
    end_time_seconds     INTEGER,
    duration_seconds     INTEGER,
    status               VARCHAR(50),
    error_message        VARCHAR(255),
    instagram_post_id    VARCHAR(255),
    created_at           TIMESTAMP,
    published_at         TIMESTAMP,
    promotion_id         BIGINT REFERENCES promotion(id)
);

-----------------------------------------------------------
-- instagram_token
-----------------------------------------------------------
CREATE TABLE instagram_token (
    id                   BIGSERIAL PRIMARY KEY,
    access_token         VARCHAR(255),
    instagram_user_id    VARCHAR(255),
    instagram_username   VARCHAR(255),
    expires_at           TIMESTAMP,
    created_at           TIMESTAMP,
    user_id              BIGINT REFERENCES users(id)
);

-----------------------------------------------------------
-- royalty_statement
-----------------------------------------------------------
CREATE TABLE royalty_statement (
    id                      BIGSERIAL PRIMARY KEY,
    user_id                 BIGINT REFERENCES users(id),
    platform                VARCHAR(255),
    statement_period_start  DATE,
    statement_period_end    DATE,
    revenue_amount          NUMERIC(10,2),
    views_count             BIGINT,
    cpm                     NUMERIC(8,2),
    is_anonymized           BOOLEAN,
    ocr_text                TEXT,
    pdf_url                 VARCHAR(500),
    status                  VARCHAR(255),
    created_at              TIMESTAMP
);

-----------------------------------------------------------
-- film_metadata
-----------------------------------------------------------
CREATE TABLE film_metadata (
    id                          BIGSERIAL PRIMARY KEY,
    movie_id                    BIGINT UNIQUE REFERENCES movie(id),
    imdb_id                     VARCHAR(255),
    cast_social_reach           INTEGER,
    visual_tone_score           NUMERIC(5,2),
    letterboxd_activity_score   NUMERIC(5,2),
    genre_heat_score            NUMERIC(5,2),
    created_at                  TIMESTAMP,
    updated_at                  TIMESTAMP
);

-----------------------------------------------------------
-- valuation_result
-----------------------------------------------------------
CREATE TABLE valuation_result (
    id                       BIGSERIAL PRIMARY KEY,
    film_metadata_id         BIGINT REFERENCES film_metadata(id),
    platform                 VARCHAR(255),
    valuation_type           VARCHAR(255),
    min_value                NUMERIC(10,2),
    max_value                NUMERIC(10,2),
    currency                 VARCHAR(3),
    territory                VARCHAR(255),
    confidence_score         NUMERIC(3,2),
    period                   VARCHAR(255),
    calculated_at            TIMESTAMP,
    estimated_views          BIGINT,
    fast_channel_suitability VARCHAR(255)
);

-----------------------------------------------------------
-- deal_offer
-----------------------------------------------------------
CREATE TABLE deal_offer (
    id                       BIGSERIAL PRIMARY KEY,
    user_id                  BIGINT REFERENCES users(id),
    film_metadata_id         BIGINT REFERENCES film_metadata(id),
    platform                 VARCHAR(255),
    offer_amount             NUMERIC(10,2),
    term_years               INTEGER,
    territory                VARCHAR(255),
    deal_grade               VARCHAR(255),
    market_variance_percent  NUMERIC(5,2),
    market_value_min         NUMERIC(10,2),
    market_value_max         NUMERIC(10,2),
    created_at               TIMESTAMP
);

-----------------------------------------------------------
-- platform_rate
-----------------------------------------------------------
CREATE TABLE platform_rate (
    id              BIGSERIAL PRIMARY KEY,
    platform        VARCHAR(255),
    rate_type        VARCHAR(255),
    territory       VARCHAR(255),
    genre           VARCHAR(255),
    rate_value      NUMERIC(10,2),
    effective_date  DATE,
    source          VARCHAR(255),
    data_points     INTEGER
);
