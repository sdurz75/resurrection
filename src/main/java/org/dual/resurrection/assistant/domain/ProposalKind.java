package org.dual.resurrection.assistant.domain;

/**
 * Cosa fa una proposta accettata: crea cibi in anagrafica (e, con una quantita', li registra), registra dei consumi, aggiunge (o aggiorna) la porzione di un cibo
 * che c'e' gia' oppure salva un pasto-scorciatoia coi cibi che c'erano gia'.
 */
public enum ProposalKind {
    FOOD, INTAKE, PORTION, MEAL
}
