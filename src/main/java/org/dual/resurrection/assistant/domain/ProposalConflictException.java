package org.dual.resurrection.assistant.domain;

/**
 * La proposta e' gia' stata decisa nell'altro modo (si accetta una proposta scartata, o si scarta una accettata): nessun effetto, ma chi ha cliccato deve
 * saperlo (409). Ripetere la STESSA decisione invece non e' un conflitto. {@code messageKey} e' del bundle dell'app.
 */
public class ProposalConflictException extends RuntimeException {

    private final String messageKey;

    public ProposalConflictException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
