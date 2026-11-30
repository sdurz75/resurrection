package org.dual.resurrection.food.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class NutrientsTest {

    private static Nutrients n(String kcal, String protein, String carbs, String fat, String satFat) {
        return new Nutrients(new BigDecimal(kcal), new BigDecimal(protein), new BigDecimal(carbs), new BigDecimal(fat), new BigDecimal(satFat));
    }

    @Test
    void scalesPer100ToTheQuantityKeepingLabelKcal() {
        Nutrients scaled = n("350", "12", "72", "1.5", "0.3").forQuantity(new BigDecimal("80.5"));

        assertThat(scaled.kcal()).isEqualByComparingTo("281.75");
        assertThat(scaled.protein()).isEqualByComparingTo("9.66");
        assertThat(scaled.fat()).isEqualByComparingTo("1.21");
    }

    @Test
    void fiberIsOptionalUnknownIsNotZeroAndTotalsCountOnlyKnownValues() {
        Nutrients withFiber = new Nutrients(new BigDecimal("100"), BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("8"));
        Nutrients without = n("100", "1", "1", "1", "0");

        assertThat(without.fiber()).isNull();
        assertThat(without.forQuantity(new BigDecimal("50")).fiber()).isNull();
        assertThat(withFiber.forQuantity(new BigDecimal("50")).fiber()).isEqualByComparingTo("4");
        assertThat(without.plus(without).fiber()).as("nessun dato noto: resta non noto").isNull();
        assertThat(withFiber.plus(without).fiber()).as("conta solo dove e' indicata").isEqualByComparingTo("8");
        assertThat(Nutrients.ZERO.plus(withFiber).fiber()).isEqualByComparingTo("8");
        assertThat(new Nutrients(BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ONE, BigDecimal.ZERO, new BigDecimal("-1")).isInvalid()).isTrue();
    }

    @Test
    void sumsAndStartsFromZero() {
        Nutrients total = Nutrients.ZERO.plus(n("100", "1", "2", "3", "1")).plus(n("50", "0.5", "0", "1", "0.5"));

        assertThat(total).isEqualTo(n("150", "1.5", "2", "4", "1.5"));
    }

    @Test
    void flagsNegativeValuesAndSaturatedAboveTotalFat() {
        assertThat(n("100", "1", "1", "1", "1").isInvalid()).isFalse();
        assertThat(n("100", "1", "1", "1", "1.5").isInvalid()).isTrue();
        assertThat(n("-1", "1", "1", "1", "0").isInvalid()).isTrue();
    }

    @Test
    void treatsMissingValuesAsZero() {
        assertThat(new Nutrients(null, null, null, null, null)).isEqualTo(Nutrients.ZERO);
    }
}
