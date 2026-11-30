package org.dual.resurrection.assistant.domain;

/** La proposta non esiste o non e' della persona corrente (le due cose non si distinguono: 404). */
public class ProposalNotFoundException extends RuntimeException {

    public ProposalNotFoundException() {
        super("proposal not found");
    }
}
