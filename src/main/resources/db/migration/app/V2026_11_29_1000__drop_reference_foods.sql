-- APP: rimossa la banca dati di riferimento (USDA): tutti i cibi si inseriscono a mano. I cibi e le proposte che ne portavano l'origine (REFERENCE)
-- diventano MANUAL: i valori restano, e' la sola etichetta di provenienza a sparire.
UPDATE rs_food SET source = 'MANUAL', source_url = NULL WHERE source = 'REFERENCE';
UPDATE rs_proposal_item SET source = 'MANUAL', source_url = NULL WHERE source = 'REFERENCE';
DROP TABLE rs_ref_food_name;
DROP TABLE rs_ref_food;
