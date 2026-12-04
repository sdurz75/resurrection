-- APP: l'obiettivo delle fibre non e' piu' configurabile: e' fisso a 25 g al giorno. Il CHECK chk_rs_goal_fiber_positive cade con la colonna.
ALTER TABLE rs_goal DROP COLUMN fiber;
