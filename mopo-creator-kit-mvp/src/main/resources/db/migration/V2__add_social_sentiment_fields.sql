-- V2: Add richer social sentiment analysis fields to movie_rating
-- Supports real Twitter/X API data and LLM-powered sentiment analysis

ALTER TABLE movie_rating ADD COLUMN ai_sentiment_analysis TEXT;
ALTER TABLE movie_rating ADD COLUMN positive_sentiment_pct INTEGER;
ALTER TABLE movie_rating ADD COLUMN negative_sentiment_pct INTEGER;
ALTER TABLE movie_rating ADD COLUMN neutral_sentiment_pct INTEGER;
ALTER TABLE movie_rating ADD COLUMN key_themes VARCHAR(1000);
ALTER TABLE movie_rating ADD COLUMN notable_quotes TEXT;
ALTER TABLE movie_rating ADD COLUMN audience_enthusiasm VARCHAR(50);
ALTER TABLE movie_rating ADD COLUMN controversy_level VARCHAR(50);
ALTER TABLE movie_rating ADD COLUMN total_engagement BIGINT;
ALTER TABLE movie_rating ADD COLUMN total_likes BIGINT;
ALTER TABLE movie_rating ADD COLUMN total_retweets BIGINT;
ALTER TABLE movie_rating ADD COLUMN data_source VARCHAR(50);
