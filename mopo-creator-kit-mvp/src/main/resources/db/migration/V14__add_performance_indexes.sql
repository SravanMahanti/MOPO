-- V14: Add performance indexes for improved query efficiency
-- Indexes on frequently queried columns to optimize filtering, sorting, and joins

-- Columns required by indexes below (promotion started minimal in V1)
ALTER TABLE promotion ADD COLUMN IF NOT EXISTS movie_id BIGINT REFERENCES movie(id);
ALTER TABLE promotion ADD COLUMN IF NOT EXISTS status VARCHAR(255);

-----------------------------------------------------------
-- Movie table indexes
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_movie_genre ON movie(genre);
CREATE INDEX IF NOT EXISTS idx_movie_language ON movie(language);
CREATE INDEX IF NOT EXISTS idx_movie_release_date ON movie(release_date DESC);
CREATE INDEX IF NOT EXISTS idx_movie_title ON movie(title);

-- Full-text search index on title and description
CREATE INDEX IF NOT EXISTS idx_movie_title_description_gin
    ON movie USING GIN(to_tsvector('english', title || ' ' || COALESCE(description, '')));

-----------------------------------------------------------
-- Promotion table indexes
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_promotion_movie_id ON promotion(movie_id);
CREATE INDEX IF NOT EXISTS idx_promotion_user_id ON promotion(owner_id);
CREATE INDEX IF NOT EXISTS idx_promotion_status ON promotion(status);

-----------------------------------------------------------
-- Fan engagement tables indexes
-----------------------------------------------------------
-- fan_favorite indexes
CREATE INDEX IF NOT EXISTS idx_fan_favorite_movie_id ON fan_favorite(movie_id);
CREATE INDEX IF NOT EXISTS idx_fan_favorite_composite ON fan_favorite(user_id, movie_id);

-- fan_watchlist indexes
CREATE INDEX IF NOT EXISTS idx_fan_watchlist_movie_id ON fan_watchlist(movie_id);
CREATE INDEX IF NOT EXISTS idx_fan_watchlist_composite ON fan_watchlist(user_id, movie_id);

-- fan_follow indexes
CREATE INDEX IF NOT EXISTS idx_fan_follow_composite ON fan_follow(follower_id, following_id);

-----------------------------------------------------------
-- Campaign table indexes
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_campaign_start_date ON campaign(start_date);
CREATE INDEX IF NOT EXISTS idx_campaign_end_date ON campaign(end_date);
CREATE INDEX IF NOT EXISTS idx_campaign_type ON campaign(campaign_type);
CREATE INDEX IF NOT EXISTS idx_campaign_status_date ON campaign(status, start_date, end_date);

-----------------------------------------------------------
-- Campaign entry indexes
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_campaign_entry_user_id ON campaign_entry(user_id);
CREATE INDEX IF NOT EXISTS idx_campaign_entry_composite ON campaign_entry(campaign_id, user_id);

-----------------------------------------------------------
-- Piracy report indexes (schema uses risk_level, not status)
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_piracy_report_movie_id ON piracy_report(movie_id);
CREATE INDEX IF NOT EXISTS idx_piracy_report_risk_level ON piracy_report(risk_level);
CREATE INDEX IF NOT EXISTS idx_piracy_report_movie_risk ON piracy_report(movie_id, risk_level);

-----------------------------------------------------------
-- Supercut indexes (V1 schema: promotion_id, not movie_id/user_id)
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_supercut_promotion_id ON supercut(promotion_id);
CREATE INDEX IF NOT EXISTS idx_supercut_status ON supercut(status);

-----------------------------------------------------------
-- User table indexes
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_users_role ON users(role);

-- Note: unique email index already exists in V1 as idx_users_email

-----------------------------------------------------------
-- Notification indexes
-----------------------------------------------------------
-- Note: indexes already exist in V7 but adding status index for additional filtering
CREATE INDEX IF NOT EXISTS idx_notification_is_read ON notification(is_read);

-----------------------------------------------------------
-- Community tables indexes
-----------------------------------------------------------
-- discussion_thread indexes
CREATE INDEX IF NOT EXISTS idx_discussion_thread_user_id ON discussion_thread(creator_id);
CREATE INDEX IF NOT EXISTS idx_discussion_thread_movie_user ON discussion_thread(movie_id, creator_id);

-- fan_theory indexes
CREATE INDEX IF NOT EXISTS idx_fan_theory_user_movie ON fan_theory(user_id, movie_id);
CREATE INDEX IF NOT EXISTS idx_fan_theory_movie_created ON fan_theory(movie_id, created_at DESC);

-- discussion_reply indexes
CREATE INDEX IF NOT EXISTS idx_discussion_reply_user_id ON discussion_reply(user_id);

-----------------------------------------------------------
-- Gamification tables indexes
-----------------------------------------------------------
-- fan_badge indexes
CREATE INDEX IF NOT EXISTS idx_fan_badge_badge_type ON fan_badge(badge_type);

-- fan_points_ledger indexes
CREATE INDEX IF NOT EXISTS idx_fan_points_ledger_activity ON fan_points_ledger(activity_type);
CREATE INDEX IF NOT EXISTS idx_fan_points_ledger_user_created ON fan_points_ledger(user_id, created_at DESC);

-- fan_reward_redemption indexes
CREATE INDEX IF NOT EXISTS idx_fan_reward_redemption_created ON fan_reward_redemption(redeemed_at DESC);

-----------------------------------------------------------
-- Additional composite and temporal indexes for analytics
-----------------------------------------------------------
-- Movie reviews for efficient lookups
CREATE INDEX IF NOT EXISTS idx_movie_review_composite ON movie_review(movie_id, user_id);
CREATE INDEX IF NOT EXISTS idx_movie_review_created ON movie_review(created_at DESC);

-- Fan activity for tracking and recommendations
CREATE INDEX IF NOT EXISTS idx_fan_activity_movie_id ON fan_activity(movie_id);
CREATE INDEX IF NOT EXISTS idx_fan_activity_created ON fan_activity(activity_at DESC);

-- Fan comments for efficient retrieval
CREATE INDEX IF NOT EXISTS idx_fan_comment_created ON fan_comment(created_at DESC);

-- Campaign views for analytics
CREATE INDEX IF NOT EXISTS idx_campaign_view_timestamp ON campaign_view(viewed_at DESC);

-----------------------------------------------------------
-- Ticket sales indexes for reporting
-----------------------------------------------------------
CREATE INDEX IF NOT EXISTS idx_ticket_sales_movie_id ON ticket_sales(movie_id);
CREATE INDEX IF NOT EXISTS idx_ticket_sales_sales_date ON ticket_sales(sales_date);
CREATE INDEX IF NOT EXISTS idx_ticket_sales_movie_date ON ticket_sales(movie_id, sales_date);
