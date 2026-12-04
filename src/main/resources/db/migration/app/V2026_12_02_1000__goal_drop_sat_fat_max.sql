-- APP: il tetto dei grassi saturi non e' piu' configurabile: e' il 10% delle kcal obiettivo (1 g = 9 kcal), calcolato al volo.
-- Il DROP COLUMN toglie anche il CHECK multi-colonna: si ricrea senza sat_fat_max.
ALTER TABLE rs_goal DROP COLUMN sat_fat_max;
ALTER TABLE rs_goal ADD CONSTRAINT chk_rs_goal_positive CHECK ((kcal IS NULL OR kcal > 0) AND (protein IS NULL OR protein > 0)
    AND (carbs IS NULL OR carbs > 0) AND (fat IS NULL OR fat > 0));
