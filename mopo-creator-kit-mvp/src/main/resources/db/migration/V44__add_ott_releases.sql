-- V44: OTT releases — weekly Telugu OTT premieres, grouped by platform.
--
-- WHAT THIS IS
--   The "OTT Releases This Week" page (/ott-releases) reads this table.
--   Each row is one title on one platform on one date. A title on two
--   platforms (e.g. Secret Soldier on ETV Win Dec 3 AND Sun NXT Dec 4)
--   is two rows — the page groups by platform, so that is correct.
--
-- SOURCES (verified Dec 6, 2026 — do not invent rows, add only titles
-- with a confirmed platform + date from one of these)
--   * 123Telugu weekly article, 30 Nov 2026:
--     https://www.123telugu.com/mnews/ott-releases-from-nov-30-to-dec-6-what-to-watch-this-week-on-netflix-prime-video-and-others-hk.html
--   * Hyderabad Mail, 3 Dec 2026:
--     https://hyderabadmail.com/telugu-ott-releases-this-week-melbourne-mates-itllu-arjuna-srimathi-december-2026/
--   * TeluguSwag weekly page (updated 3 Dec 2026):
--     https://teluguswag.com/telugu-ott-releases-this-week/
--   * TMDB discover (digital releases, type 4, region IN) — the backend
--     merges live TMDB results with this table at read time; TMDB rows
--     are never written here.
--
-- HOW THE WEEKLY CHECK UPDATES THIS (no code change needed)
--   Each week, add a NEW migration file V{next}__ott_releases_week_YYYY_MM_DD.sql
--   with INSERT rows for that week's titles (same columns, source='MANUAL'),
--   or INSERT directly into the live database and copy the rows into the
--   next migration so a fresh deploy keeps them. Never edit this file's
--   rows in place — Flyway has already applied it.
--   To correct a row: UPDATE ott_release SET ... WHERE title = '...' AND platform = '...';
--   To remove a row: DELETE FROM ott_release WHERE title = '...' AND platform = '...';
--
-- DATE CONFLICTS, recorded honestly (sources disagree; the seeded value
-- is the one two or more sources agree on)
--   * Summer Holidays / SonyLIV: OTTplay listed Dec 3; 123Telugu and
--     Hyderabad Mail both say Dec 4 — seeded Dec 4.
--   * Secret Soldier: ETV Win Dec 3, Sun NXT Dec 4 — seeded as two rows.
--   * Premaku Jai / Prime Video Dec 1 is a RENTAL premiere, not flatrate.
--   * Click Click / ETV Win Dec 6 is a SHORT film (Katha Sudha series).
--   * Modern Missamma could not be verified with a platform + date from
--     any checked source, so it is deliberately left out — add it only
--     when a source confirms platform + date. (Itllu Arjuna WAS verified
--     — Prime Video, Dec 4, Hyderabad Mail — and IS seeded below.)
--   * Melbourne Mates is a SERIES — excluded on purpose: this page is
--     movies only (MOPO's catalog is movies-only).

CREATE TABLE IF NOT EXISTS ott_release (
    id               BIGSERIAL PRIMARY KEY,
    title            VARCHAR(255) NOT NULL,
    platform         VARCHAR(100) NOT NULL,
    ott_release_date DATE NOT NULL,
    origin           VARCHAR(20) NOT NULL DEFAULT 'ORIGINAL',
    source           VARCHAR(20) NOT NULL DEFAULT 'MANUAL',
    tmdb_id          INTEGER,
    created_at       TIMESTAMP DEFAULT NOW(),
    updated_at       TIMESTAMP DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_ott_release_date ON ott_release(ott_release_date);
CREATE INDEX IF NOT EXISTS idx_ott_release_title ON ott_release(title);

-- Week of 30 Nov – 6 Dec 2026 ("this week" when seeded; becomes "still new" after)
INSERT INTO ott_release (title, platform, ott_release_date, origin, source) VALUES
    ('Srimathi', 'ZEE5', DATE '2026-12-04', 'ORIGINAL', 'MANUAL'),
    ('Summer Holidays', 'SonyLIV', DATE '2026-12-04', 'ORIGINAL', 'MANUAL'),
    ('Secret Soldier', 'ETV Win', DATE '2026-12-03', 'ORIGINAL', 'MANUAL'),
    ('Secret Soldier', 'Sun NXT', DATE '2026-12-04', 'ORIGINAL', 'MANUAL'),
    ('Itllu Arjuna', 'Prime Video', DATE '2026-12-04', 'ORIGINAL', 'MANUAL'),
    ('Scene', 'Netflix', DATE '2026-12-04', 'DUBBED', 'MANUAL'),
    ('Premaku Jai', 'Prime Video', DATE '2026-12-01', 'ORIGINAL', 'MANUAL'),
    ('Click Click', 'ETV Win', DATE '2026-12-06', 'ORIGINAL', 'MANUAL');

-- Still new: 12–27 Nov 2026 (shown under "Still new" until they age out)
INSERT INTO ott_release (title, platform, ott_release_date, origin, source) VALUES
    ('Aadarsha Kutumbam House No: 47', 'Netflix', DATE '2026-11-27', 'ORIGINAL', 'MANUAL'),
    ('Garvidi Lakshmi', 'Prime Video', DATE '2026-11-27', 'ORIGINAL', 'MANUAL'),
    ('418', 'Netflix', DATE '2026-11-19', 'ORIGINAL', 'MANUAL'),
    ('Anumana Pakshi', 'Sun NXT', DATE '2026-11-20', 'ORIGINAL', 'MANUAL'),
    ('Crazy Kalyanam', 'aha', DATE '2026-11-20', 'ORIGINAL', 'MANUAL'),
    ('Ranabaali', 'Netflix', DATE '2026-11-13', 'ORIGINAL', 'MANUAL'),
    ('Happy Journey', 'Sun NXT', DATE '2026-11-13', 'ORIGINAL', 'MANUAL'),
    ('Pushpaka Vimanam', 'JioHotstar', DATE '2026-11-12', 'ORIGINAL', 'MANUAL'),
    ('Haiku', 'Netflix', DATE '2026-11-20', 'DUBBED', 'MANUAL'),
    ('Anbil Avan', 'SonyLIV', DATE '2026-11-20', 'DUBBED', 'MANUAL'),
    ('Jailer 2', 'Prime Video', DATE '2026-11-12', 'DUBBED', 'MANUAL');
