-- APP: nomi tradotti degli alimenti di riferimento, uno per (alimento, lingua). Il nome originale della fonte (USDA: inglese) resta in rs_ref_food.name e
-- fa da ripiego quando una lingua non ha la traduzione: aggiungere una lingua = caricare un nuovo file di nomi, nessuna modifica allo schema.
-- La ricerca guarda il nome originale e tutte le traduzioni, a prescindere dalla lingua dell'interfaccia.
CREATE TABLE rs_ref_food_name (
    ref_food_id bigint NOT NULL,
    lang        varchar(8) NOT NULL,
    name        varchar(255) NOT NULL,
    CONSTRAINT pk_rs_ref_food_name PRIMARY KEY (ref_food_id, lang),
    CONSTRAINT fk_rs_ref_food_name_food FOREIGN KEY (ref_food_id) REFERENCES rs_ref_food (id) ON DELETE CASCADE
);
