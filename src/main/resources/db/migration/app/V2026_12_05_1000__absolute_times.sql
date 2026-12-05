-- APP: i riferimenti temporali esatti sono SOLO istanti assoluti (timestamptz = UTC, nessun fuso nel dato): eaten_at, start_at, end_at. Le colonne local_date
-- di rs_intake e rs_health_workout erano derivate in scrittura nel fuso del server (e dell'export): sono tolte. Il giorno e' un raggruppamento che fa la
-- QUERY nel fuso dell'utente (finestre [inizio giorno, inizio giorno dopo) e AT TIME ZONE), come il parametro timezone delle aggregazioni di MongoDB.
-- rs_health_day.local_date resta: e' il giorno di calendario del bucket giornaliero di Apple Health, non un istante.
-- Un backup precedente entra lo stesso: l'import migra fino alla versione del backup (con local_date) e poi applica questa migrazione.
DROP INDEX idx_rs_intake_owner_date;
ALTER TABLE rs_intake DROP COLUMN local_date;
CREATE INDEX idx_rs_intake_owner_eaten ON rs_intake (owner_key, eaten_at);

DROP INDEX idx_rs_health_workout_owner_date;
ALTER TABLE rs_health_workout DROP COLUMN local_date;
CREATE INDEX idx_rs_health_workout_owner_start ON rs_health_workout (owner_key, start_at);
