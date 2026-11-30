package org.dual.resurrection.goal.domain;

/** Un rifiuto ATTESO sugli obiettivi (un valore non positivo o fuori scala): un messaggio all'utente. */
public class GoalRejectedException extends RuntimeException {

    private final String messageKey;

    public GoalRejectedException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
