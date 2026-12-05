-- V43: seed RRR's awards line (box office & awards strip, IMDb item 3).
--
-- RRR won the Academy Award and the Golden Globe for Best Original Song
-- ("Naatu Naatu", 2023). TMDB carries no awards data, so the public
-- /box-office endpoint fell back to the TMDB figures with awardsLine null
-- and the strip showed budget/worldwide only, no awards.
--
-- The endpoint returns a producer row as-is with NO TMDB fallback, so
-- this row must carry the TMDB figures too (budget $69.0M, worldwide
-- $166.6M, as returned live for movie 635) or the Budget/Worldwide cells
-- would disappear. Source is PRODUCER because the row is curated, not
-- from TMDB. Idempotent: re-running only refreshes the awards line.
INSERT INTO movie_box_office
    (movie_id, budget, opening_gross, worldwide_gross, awards_line, source, updated_at)
VALUES
    (635, 69000000, NULL, 166602994, '1 Oscar win · 1 Golden Globe win', 'PRODUCER', NOW())
ON CONFLICT (movie_id) DO UPDATE
    SET awards_line = EXCLUDED.awards_line,
        updated_at = NOW();
