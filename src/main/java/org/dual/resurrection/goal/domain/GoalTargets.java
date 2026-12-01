package org.dual.resurrection.goal.domain;

import java.math.BigDecimal;

/** Gli obiettivi giornalieri: kcal, proteine, carboidrati e grassi come riferimento, fibre come riferimento, grassi saturi come tetto. Ognuno facoltativo ({@code null}). */
public record GoalTargets(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal satFatMax, BigDecimal fiber) {

    public static final GoalTargets NONE = new GoalTargets(null, null, null, null, null, null);

    /** Senza obiettivo per le fibre. */
    public GoalTargets(BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal satFatMax) {
        this(kcal, protein, carbs, fat, satFatMax, null);
    }

    public boolean isEmpty() {
        return kcal == null && protein == null && carbs == null && fat == null && satFatMax == null && fiber == null;
    }
}
