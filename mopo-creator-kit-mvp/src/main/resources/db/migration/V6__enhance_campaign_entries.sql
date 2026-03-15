-- V6: Enhance campaign entries for full fan entry mechanics
-- Supports daily check-in, referrals, fan art submissions, and share tracking

-- Drop old unique constraint that prevents daily check-in repeats
ALTER TABLE campaign_entry DROP CONSTRAINT IF EXISTS campaign_entry_campaign_id_user_id_action_type_key;

-- Add new columns for rich entry tracking
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS entry_date DATE;
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS referral_code VARCHAR(100);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS referred_user_id BIGINT REFERENCES users(id);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS submission_url VARCHAR(500);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS submission_text VARCHAR(2000);

-- For non-repeatable actions, enforce uniqueness via a partial unique index
-- (covers ONE_CLICK_ENTER, SHARE_*, WRITE_REVIEW, WATCH_TRAILER, COMPLETE_QUIZ)
CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_unique_non_repeatable
    ON campaign_entry(campaign_id, user_id, action_type)
    WHERE action_type NOT IN ('DAILY_CHECK_IN', 'REFER_FRIEND', 'SUBMIT_FAN_ART');

-- For daily check-in, one entry per user per campaign per day
CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_daily_checkin
    ON campaign_entry(campaign_id, user_id, entry_date)
    WHERE action_type = 'DAILY_CHECK_IN';

-- For referrals, one entry per referrer per referred user per campaign
CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_referral_unique
    ON campaign_entry(campaign_id, user_id, referred_user_id)
    WHERE action_type = 'REFER_FRIEND';

CREATE INDEX IF NOT EXISTS idx_ce_referral_code ON campaign_entry(referral_code);
CREATE INDEX IF NOT EXISTS idx_ce_entry_date ON campaign_entry(entry_date);
