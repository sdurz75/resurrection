package org.dual.resurrection.food.domain;

/** Un rifiuto ATTESO (dati non validi, cibo ancora usato): un messaggio all'utente, non un guasto. {@code messageKey} e' una chiave del bundle dell'app. */
public class FoodRejectedException extends RuntimeException {

    private final String messageKey;

    public FoodRejectedException(String messageKey) {
        super(messageKey);
        this.messageKey = messageKey;
    }

    public String messageKey() {
        return messageKey;
    }
}
