package org.dual.resurrection.intake.domain;

/** Un rifiuto ATTESO sui consumi: un messaggio all'utente. {@code messageKey} e' una chiave del bundle dell'app. */
public class IntakeRejectedException extends RuntimeException {

    private final String messageKey;

    public IntakeRejectedException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
