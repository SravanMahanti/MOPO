-- V39: P2b quiz questions/answers + video-link UGC submissions
-- quiz_question holds the question bank for a campaign's quiz contest.
-- quiz_answer records one answer per question per user (unique
-- constraint enforces it at the DB level too). campaign_entry gains the
-- video-link fields for SUBMIT_FAN_ART UGC challenges: the video stays
-- on Reels/Shorts, MOPO stores only the link.

CREATE TABLE IF NOT EXISTS quiz_question (
    id            BIGSERIAL PRIMARY KEY,
    campaign_id   BIGINT NOT NULL REFERENCES campaign(id),
    question      VARCHAR(1000) NOT NULL,
    option_a      VARCHAR(500) NOT NULL,
    option_b      VARCHAR(500) NOT NULL,
    option_c      VARCHAR(500) NOT NULL,
    option_d      VARCHAR(500) NOT NULL,
    correct_index INTEGER NOT NULL,
    points        INTEGER NOT NULL DEFAULT 10,
    created_at    TIMESTAMP DEFAULT NOW()
);
CREATE INDEX IF NOT EXISTS idx_quiz_question_campaign ON quiz_question(campaign_id);

CREATE TABLE IF NOT EXISTS quiz_answer (
    id             BIGSERIAL PRIMARY KEY,
    campaign_id    BIGINT NOT NULL REFERENCES campaign(id),
    question_id    BIGINT NOT NULL REFERENCES quiz_question(id),
    user_id        BIGINT NOT NULL REFERENCES users(id),
    selected_index INTEGER NOT NULL,
    correct        BOOLEAN NOT NULL DEFAULT FALSE,
    points_earned  INTEGER NOT NULL DEFAULT 0,
    answered_at    TIMESTAMP DEFAULT NOW(),
    CONSTRAINT uq_quiz_answer UNIQUE (campaign_id, question_id, user_id)
);
CREATE INDEX IF NOT EXISTS idx_quiz_answer_campaign_user ON quiz_answer(campaign_id, user_id);

ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS video_url VARCHAR(500);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS platform VARCHAR(50);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS hashtag VARCHAR(100);
