-- APP: obiettivo giornaliero delle fibre (facoltativo, un riferimento da raggiungere come proteine e carboidrati).
ALTER TABLE rs_goal ADD COLUMN fiber numeric(8,2);
ALTER TABLE rs_goal ADD CONSTRAINT chk_rs_goal_fiber_positive CHECK (fiber IS NULL OR fiber > 0);
