package org.dual.resurrection.food.domain;

/** I dati di un cibo da creare ({@code id} nullo) o aggiornare. {@code per100} sono i valori per 100 g/ml. */
public record FoodDraft(Long id, String name, FoodUnit unit, Nutrients per100, FoodSource source, String sourceUrl, boolean logByWeight) {

    /** Un cibo registrabile anche a peso (il caso normale). */
    public FoodDraft(Long id, String name, FoodUnit unit, Nutrients per100, FoodSource source, String sourceUrl) {
        this(id, name, unit, per100, source, sourceUrl, true);
    }
}
