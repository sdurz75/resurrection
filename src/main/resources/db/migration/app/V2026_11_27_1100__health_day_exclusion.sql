-- APP: giornate di salute poco significative (orologio non indossato o indossato poco). excluded NULL = decide l'app (DayQuality: poche ore in piedi, o
-- energia attiva / a riposo molto sotto quella tipica = giornata parziale, esclusa dalle medie); TRUE = esclusa dalla persona; FALSE = inclusa dalla persona.
-- La scelta esplicita vince. stand_hours = ore in cui la persona e' stata in piedi (apple_stand_hour): la misura solo l'orologio indossato.
ALTER TABLE rs_health_day ADD COLUMN excluded boolean;
ALTER TABLE rs_health_day ADD COLUMN stand_hours integer;
