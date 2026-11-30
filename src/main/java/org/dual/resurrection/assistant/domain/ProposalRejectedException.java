package org.dual.resurrection.assistant.domain;

/** Un rifiuto ATTESO su una proposta (dati non validi, nome gia' presente all'accettazione): un messaggio all'utente. {@code messageKey} e' del bundle dell'app. */
public class ProposalRejectedException extends RuntimeException {

    private final String messageKey;

    public ProposalRejectedException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
