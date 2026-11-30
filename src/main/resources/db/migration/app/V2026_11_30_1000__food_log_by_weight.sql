-- APP: un cibo puo' essere escluso dalla scelta a peso nel registro (le sue porzioni con nome restano disponibili). Di partenza e' tutto registrabile.
ALTER TABLE rs_food ADD COLUMN log_by_weight boolean NOT NULL DEFAULT true;
