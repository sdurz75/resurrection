package org.dual.resurrection.food.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Un insieme di nutrienti (kcal, grammi di proteine, carboidrati, grassi, grassi saturi e, facoltative, fibre; {@code fiber} nullo = dato non noto, mai zero). Tutta l'aritmetica del tracker sta qui: scalare e sommare lo fa il
 * codice, mai il modello. Le kcal sono un dato come quello dell'etichetta, non derivate dai grammi.
 */
public record Nutrients(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal satFat, BigDecimal fiber) {

    public static final Nutrients ZERO = new Nutrients(BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, null);

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);
    private static final int SCALE = 2;

    public Nutrients {
        kcal = norm(kcal);
        protein = norm(protein);
        carbs = norm(carbs);
        fat = norm(fat);
        satFat = norm(satFat);
        fiber = fiber == null ? null : norm(fiber);
    }

    /** Senza fibre (dato non noto). */
    public Nutrients(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal satFat) {
        this(kcal, protein, carbs, fat, satFat, null);
    }

    /** I nutrienti di {@code quantity} (g o ml) di un cibo i cui valori, {@code this}, sono per 100. */
    public Nutrients forQuantity(BigDecimal quantity) {
        return new Nutrients(scale(kcal, quantity), scale(protein, quantity), scale(carbs, quantity), scale(fat, quantity), scale(satFat, quantity), fiber == null ? null : scale(fiber, quantity));
    }

    public Nutrients plus(Nutrients other) {
        return new Nutrients(kcal.add(other.kcal), protein.add(other.protein), carbs.add(other.carbs), fat.add(other.fat), satFat.add(other.satFat), sum(fiber, other.fiber));
    }

    /** La differenza {@code this - other} (puo' essere negativa): le fibre non note contano zero, ma se lo sono entrambe resta non noto. */
    public Nutrients minus(Nutrients other) {
        BigDecimal fiberDelta = fiber == null && other.fiber == null ? null : (fiber == null ? BigDecimal.ZERO : fiber).subtract(other.fiber == null ? BigDecimal.ZERO : other.fiber);
        return new Nutrients(kcal.subtract(other.kcal), protein.subtract(other.protein), carbs.subtract(other.carbs), fat.subtract(other.fat), satFat.subtract(other.satFat), fiberDelta);
    }

    /** Vero se un valore e' negativo oppure i grassi saturi superano i grassi. */
    public boolean isInvalid() {
        return kcal.signum() < 0 || protein.signum() < 0 || carbs.signum() < 0 || fat.signum() < 0 || satFat.signum() < 0 || (fiber != null && fiber.signum() < 0) || satFat.compareTo(fat) > 0;
    }

    /**
     * Vero se questi valori, letti come PER 100 g/ml, sono fisicamente possibili: nessun macronutriente oltre 100 g, la loro somma entro 105 g (arrotondamenti
     * delle etichette), saturi entro i grassi, al massimo 950 kcal (il grasso puro ne ha circa 900). Serve a scartare una lettura sbagliata del modello.
     */
    public boolean isPlausiblePer100() {
        BigDecimal hundred = HUNDRED;
        return !isInvalid() && protein.compareTo(hundred) <= 0 && (fiber == null || fiber.compareTo(hundred) <= 0) && carbs.compareTo(hundred) <= 0 && fat.compareTo(hundred) <= 0
                && protein.add(carbs).add(fat).compareTo(BigDecimal.valueOf(105)) <= 0 && kcal.compareTo(BigDecimal.valueOf(950)) <= 0;
    }

    /** Riporta a 100 g/ml valori riferiti a una porzione di {@code servingAmount} g/ml. */
    public Nutrients per100From(BigDecimal servingAmount) {
        return new Nutrients(up(kcal, servingAmount), up(protein, servingAmount), up(carbs, servingAmount), up(fat, servingAmount), up(satFat, servingAmount), fiber == null ? null : up(fiber, servingAmount));
    }

    /** Somma di due fibre: un dato non noto non conta, se lo sono entrambi resta non noto. */
    private static BigDecimal sum(BigDecimal a, BigDecimal b) {
        return a == null ? b : b == null ? a : a.add(b);
    }

    private static BigDecimal up(BigDecimal value, BigDecimal servingAmount) {
        return value.multiply(HUNDRED).divide(servingAmount, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal scale(BigDecimal per100, BigDecimal quantity) {
        return per100.multiply(quantity).divide(HUNDRED, SCALE, RoundingMode.HALF_UP);
    }

    private static BigDecimal norm(BigDecimal value) {
        return (value == null ? BigDecimal.ZERO : value).setScale(SCALE, RoundingMode.HALF_UP);
    }
}
