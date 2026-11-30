-- APP: le fibre (g), dato FACOLTATIVO: NULL = non noto (mai zero). Per 100 g/ml nei cibi e nelle voci delle proposte, totale della quantita' nello
-- snapshot del consumo. I totali sommano solo i valori noti.
ALTER TABLE rs_food ADD COLUMN fiber_100 numeric(8,2);
ALTER TABLE rs_food ADD CONSTRAINT chk_rs_food_fiber CHECK (fiber_100 IS NULL OR fiber_100 >= 0);
ALTER TABLE rs_proposal_item ADD COLUMN fiber_100 numeric(8,2);
ALTER TABLE rs_intake ADD COLUMN fiber numeric(9,2);
