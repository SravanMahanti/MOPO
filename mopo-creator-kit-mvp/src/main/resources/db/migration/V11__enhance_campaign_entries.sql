-- V11: Enhance campaign entries for full fan entry mechanics

ALTER TABLE campaign_entry DROP CONSTRAINT IF EXISTS campaign_entry_campaign_id_user_id_action_type_key;

ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS entry_date DATE;
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS referral_code VARCHAR(100);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS referred_user_id BIGINT REFERENCES users(id);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS submission_url VARCHAR(500);
ALTER TABLE campaign_entry ADD COLUMN IF NOT EXISTS submission_text VARCHAR(2000);

CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_unique_non_repeatable
    ON campaign_entry(campaign_id, user_id, action_type)
    WHERE action_type NOT IN ('DAILY_CHECK_IN', 'REFER_FRIEND', 'SUBMIT_FAN_ART');

CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_daily_checkin
    ON campaign_entry(campaign_id, user_id, entry_date)
    WHERE action_type = 'DAILY_CHECK_IN';

CREATE UNIQUE INDEX IF NOT EXISTS idx_ce_referral_unique
    ON campaign_entry(campaign_id, user_id, referred_user_id)
    WHERE action_type = 'REFER_FRIEND';

CREATE INDEX IF NOT EXISTS idx_ce_referral_code ON campaign_entry(referral_code);
CREATE INDEX IF NOT EXISTS idx_ce_entry_date ON campaign_entry(entry_date);
