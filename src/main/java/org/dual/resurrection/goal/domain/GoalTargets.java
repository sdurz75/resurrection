package org.dual.resurrection.goal.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Gli obiettivi giornalieri: kcal, proteine e grassi (tetto). Ognuno facoltativo ({@code null}).
 * Fibre, carboidrati e tetto dei grassi saturi non si configurano: le fibre sono fisse ({@link #fiber()}), gli altri derivati dalle kcal ({@link #carbs()} con tetto {@link #carbsMax()}, {@link #satFatMax()}).
 */
public record GoalTargets(BigDecimal kcal, BigDecimal protein, BigDecimal fat) {

    public static final GoalTargets NONE = new GoalTargets(null, null, null);

    private static final BigDecimal FIBER_GRAMS = new BigDecimal("25");

    /** Quota delle kcal giornaliere che i grassi saturi non devono superare. */
    private static final BigDecimal SAT_FAT_SHARE = new BigDecimal("0.10");
    private static final BigDecimal KCAL_PER_GRAM_FAT = new BigDecimal("9");
    /** Quota delle kcal giornaliere coperta dai carboidrati. */
    private static final BigDecimal CARBS_SHARE = new BigDecimal("0.45");
    /** Quota delle kcal giornaliere oltre la quale i carboidrati sono troppi. */
    private static final BigDecimal CARBS_CAP_SHARE = new BigDecimal("0.75");
    private static final BigDecimal KCAL_PER_GRAM_CARBS = new BigDecimal("4");

    /** Le fibre: 25 g al giorno per tutti, senza dipendere dalle kcal. */
    public BigDecimal fiber() {
        return FIBER_GRAMS;
    }

    /** I grammi di carboidrati: il 45% delle kcal obiettivo a 4 kcal al grammo; nullo senza obiettivo kcal. */
    public BigDecimal carbs() {
        return grams(CARBS_SHARE, KCAL_PER_GRAM_CARBS);
    }

    /** Il tetto dei carboidrati in grammi: il 75% delle kcal obiettivo a 4 kcal al grammo; nullo senza obiettivo kcal. */
    public BigDecimal carbsMax() {
        return grams(CARBS_CAP_SHARE, KCAL_PER_GRAM_CARBS);
    }

    /** Il tetto dei grassi saturi in grammi: il 10% delle kcal obiettivo a 9 kcal al grammo; nullo senza obiettivo kcal. */
    public BigDecimal satFatMax() {
        return grams(SAT_FAT_SHARE, KCAL_PER_GRAM_FAT);
    }

    private BigDecimal grams(BigDecimal share, BigDecimal kcalPerGram) {
        return kcal == null ? null : kcal.multiply(share).divide(kcalPerGram, 1, RoundingMode.HALF_UP);
    }

    /** Vero se nessun obiettivo e' impostato: le fibre, fisse, non contano. */
    public boolean isEmpty() {
        return kcal == null && protein == null && fat == null;
    }
}
