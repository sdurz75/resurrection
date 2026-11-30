package org.dual.resurrection.intake.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * La ripartizione STIMATA dell'energia fra i macronutrienti (4 kcal per grammo di proteine e carboidrati, 9 per i grassi), in percentuale della loro somma:
 * le tre quote fanno 100. Non usa le kcal registrate (quelle delle etichette non tornano con 4/4/9: fibre, alcol, arrotondamenti). {@code satFatPct} e' la
 * quota dei grassi saturi sulla stessa somma. Tutto nullo se non c'e' nulla da ripartire.
 */
public record EnergySplit(BigDecimal proteinPct, BigDecimal carbsPct, BigDecimal fatPct, BigDecimal satFatPct) {

    private static final BigDecimal FOUR = BigDecimal.valueOf(4);
    private static final BigDecimal NINE = BigDecimal.valueOf(9);
    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    public static EnergySplit of(Nutrients n) {
        BigDecimal protein = n.protein().multiply(FOUR);
        BigDecimal carbs = n.carbs().multiply(FOUR);
        BigDecimal fat = n.fat().multiply(NINE);
        BigDecimal sum = protein.add(carbs).add(fat);
        if (sum.signum() == 0) {
            return new EnergySplit(null, null, null, null);
        }
        BigDecimal p = pct(protein, sum);
        BigDecimal c = pct(carbs, sum);
        // Il resto va ai grassi: le tre quote arrotondate fanno sempre 100.
        return new EnergySplit(p, c, HUNDRED.subtract(p).subtract(c), pct(n.satFat().multiply(NINE), sum));
    }

    public boolean isEmpty() {
        return proteinPct == null;
    }

    private static BigDecimal pct(BigDecimal part, BigDecimal sum) {
        return part.multiply(HUNDRED).divide(sum, 0, RoundingMode.HALF_UP);
    }
}
