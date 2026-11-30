-- APP: foto facoltativa di un cibo. Il nome del file (generato da IImageStorageService, mai derivato dall'originale) e' dichiarato in ResurrectionBlobReferences
-- perche' il backup includa il binario.
ALTER TABLE rs_food ADD COLUMN photo_filename varchar(255);
