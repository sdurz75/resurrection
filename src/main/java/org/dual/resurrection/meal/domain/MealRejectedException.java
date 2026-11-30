package org.dual.resurrection.meal.domain;

/** Un rifiuto ATTESO sui pasti: un messaggio all'utente. {@code messageKey} e' una chiave del bundle dell'app. */
public class MealRejectedException extends RuntimeException {

    private final String messageKey;

    public MealRejectedException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
