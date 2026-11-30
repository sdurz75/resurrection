-- APP: giro vita e metriche cardio-respiratorie giornaliere importate da Apple Health (DATI SANITARI: mai nei log, negli eventi o nella chat). Tutte facoltative:
-- un import le scrive solo se il file contiene la metrica. Giro vita in cm; frequenze in battiti o atti al minuto; HRV in ms; VO2 max in ml/(kg*min).
ALTER TABLE rs_health_day
    ADD COLUMN waist_cm    numeric(5,1),
    ADD COLUMN resting_hr  numeric(5,1),
    ADD COLUMN walking_hr  numeric(5,1),
    ADD COLUMN hrv_ms      numeric(6,1),
    ADD COLUMN vo2_max     numeric(5,1),
    ADD COLUMN resp_rate   numeric(5,1);
