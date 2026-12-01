-- APP: la proposta di un nuovo cibo «solo porzione» porta fino alla conferma il nome e la quantita' della sua porzione (null = registrabile anche a peso).
ALTER TABLE rs_proposal_item ADD COLUMN portion_label varchar(80), ADD COLUMN portion_amount numeric;
