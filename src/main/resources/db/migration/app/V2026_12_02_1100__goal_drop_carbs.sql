-- APP: l'obiettivo dei carboidrati non e' piu' configurabile: e' il 45% delle kcal obiettivo (1 g = 4 kcal), calcolato al volo.
-- Il DROP COLUMN toglie anche il CHECK multi-colonna: si ricrea senza carbs.
ALTER TABLE rs_goal DROP COLUMN carbs;
ALTER TABLE rs_goal DROP CONSTRAINT IF EXISTS chk_rs_goal_positive;
ALTER TABLE rs_goal ADD CONSTRAINT chk_rs_goal_positive CHECK ((kcal IS NULL OR kcal > 0) AND (protein IS NULL OR protein > 0) AND (fat IS NULL OR fat > 0));
