package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.DayTotals;
import org.junit.jupiter.api.Test;

/** Il bilancio solo dove e' onesto: entrambe le energie, pasti registrati, oggi escluso. */
class EnergyBalanceTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 11, 27);

    private static HealthDay health(LocalDate date, String active, String basal) {
        HealthDay day = new HealthDay("x", date);
        day.merge(new DayValues(date, active == null ? null : new BigDecimal(active), basal == null ? null : new BigDecimal(basal), null, null, null));
        return day;
    }

    private static DayTotals eaten(LocalDate date, String kcal, int entries) {
        return new DayTotals(date, new Nutrients(new BigDecimal(kcal), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), entries);
    }

    @Test
    void onlyDaysWithBothSidesCount() {
        LocalDate d1 = TODAY.minusDays(3);
        LocalDate d2 = TODAY.minusDays(2);
        LocalDate d3 = TODAY.minusDays(1);
        EnergyBalance balance = EnergyBalance.of(
                List.of(eaten(d1, "2000", 3), eaten(d2, "0", 0), eaten(d3, "1500", 2), eaten(TODAY, "500", 1)),
                List.of(health(d1, "500", "1700"), health(d2, "400", "1700"), health(d3, "300", null), health(TODAY, "100", "900")),
                TODAY, DayQuality.Typical.NONE);

        // d1: 2000 - 2200 = -200; d2 non registrato; d3 senza energia a riposo; oggi escluso
        assertThat(balance.balance()).containsOnlyKeys(d1);
        assertThat(balance.balance().get(d1)).isEqualByComparingTo("-200");
        assertThat(balance.averageBalance()).isEqualByComparingTo("-200");
        assertThat(balance.balanceDays()).isEqualTo(1);
        // consumate: d1 e d2 (complete), d3 no (parziale), oggi fuori dalla media
        assertThat(balance.expenditure()).containsOnlyKeys(d1, d2, TODAY);
        assertThat(balance.averageExpenditure()).isEqualByComparingTo("2150");
        assertThat(balance.expenditureDays()).isEqualTo(2);
    }

    @Test
    void withoutHealthDataThereIsNothingToShow() {
        EnergyBalance balance = EnergyBalance.of(List.of(eaten(TODAY.minusDays(1), "2000", 3)), List.of(), TODAY, DayQuality.Typical.NONE);

        assertThat(balance.hasData()).isFalse();
        assertThat(balance.averageBalance()).isNull();
    }

    /** Un giorno con l'orologio poco indossato (energia a riposo molto sotto la tipica) resta fuori, e si conta fra gli esclusi. */
    @Test
    void aPartialDayIsLeftOutAndCounted() {
        LocalDate partial = TODAY.minusDays(2);
        LocalDate full = TODAY.minusDays(1);
        EnergyBalance balance = EnergyBalance.of(List.of(eaten(partial, "1800", 2), eaten(full, "2000", 3)),
                List.of(health(partial, "120", "900"), health(full, "500", "1700")), TODAY, new DayQuality.Typical(new BigDecimal("500"), new BigDecimal("1700")));

        assertThat(balance.expenditure()).containsOnlyKeys(full);
        assertThat(balance.balance()).containsOnlyKeys(full);
        assertThat(balance.excludedDays()).isEqualTo(1);
    }
}
