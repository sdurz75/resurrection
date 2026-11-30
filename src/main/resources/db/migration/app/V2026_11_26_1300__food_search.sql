-- APP: ricerca tollerante dei cibi per nome (refusi, accenti, parole parziali): «yougurt» trova «Yogurt greco», «caffe» trova «Caffè».
-- pg_trgm e unaccent sono estensioni «trusted» da PostgreSQL 13: le crea il proprietario del database, senza superutente.
CREATE EXTENSION IF NOT EXISTS pg_trgm;
CREATE EXTENSION IF NOT EXISTS unaccent;

-- unaccent() e' STABLE (dipende dal dizionario): per un indice serve una funzione IMMUTABLE che fissi il dizionario. Funzione e dizionario sono QUALIFICATI
-- con lo schema dell'estensione: da PostgreSQL 17 CREATE INDEX (e le altre manutenzioni) girano con un search_path ristretto e un nome nudo non si trova.
DO $$
DECLARE
    ext_schema text := (SELECT n.nspname FROM pg_extension e JOIN pg_namespace n ON n.oid = e.extnamespace WHERE e.extname = 'unaccent');
BEGIN
    EXECUTE format('CREATE OR REPLACE FUNCTION rs_fold(value text) RETURNS text LANGUAGE sql IMMUTABLE PARALLEL SAFE STRICT AS %L',
                   format('SELECT lower(%I.unaccent(%L::regdictionary, value))', ext_schema, quote_ident(ext_schema) || '.unaccent'));
END
$$;

CREATE INDEX idx_rs_food_name_trgm ON rs_food USING gin (rs_fold(name) gin_trgm_ops);
