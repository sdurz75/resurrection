package org.dual.resurrection.food.domain;

/** L'unita' di base di un cibo: grammi (solidi) o millilitri (liquidi). I valori nutrizionali sono sempre per 100 di questa unita'. */
public enum FoodUnit {
    G, ML;

    /** L'etichetta breve («g», «ml»). */
    public String symbol() {
        return this == G ? "g" : "ml";
    }
}
