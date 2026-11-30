package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** Le giornate parziali: ore in piedi, energia attiva e a riposo contro quelle tipiche (mediane), scelta della persona che vince. */
class DayQualityTest {

    private static final LocalDate DAY = LocalDate.of(2026, 11, 20);
    private static final DayQuality.Typical TYPICAL = new DayQuality.Typical(new BigDecimal("600"), new BigDecimal("1700"));

    private static HealthDay day(int offset, String active, String basal, Integer stand) {
        HealthDay d = new HealthDay("x", DAY.plusDays(offset));
        d.merge(new DayValues(d.getLocalDate(), active == null ? null : new BigDecimal(active), basal == null ? null : new BigDecimal(basal), null, null,
                null, stand));
        return d;
    }

    @Test
    void theTypicalValuesAreMediansAndNeedAWeek() {
        List<HealthDay> days = new ArrayList<>();
        String[] basal = {"1700", "1650", "1720", "900", "1690", "1710"};
        for (int i = 0; i < basal.length; i++) {
            days.add(day(i, "600", basal[i], 14));
        }
        assertThat(DayQuality.typical(days).basal()).as("6 giorni: nessun riferimento").isNull();

        days.add(day(6, "600", "1680", 14));
        // la mediana non si lascia trascinare dal giorno parziale (900)
        assertThat(DayQuality.typical(days).basal()).isEqualByComparingTo("1690");
    }

    /** Come in un export reale: orologio tolto, energia a riposo quasi normale (Apple la stima) ma poche ore in piedi. */
    @Test
    void fewStandingHoursMakeADayPartialEvenWithNormalRestingEnergy() {
        assertThat(DayQuality.status(day(0, "500", "1600", 14), TYPICAL)).isEqualTo(DayQuality.Status.COUNTED);
        assertThat(DayQuality.status(day(0, "210", "1530", 2), TYPICAL)).isEqualTo(DayQuality.Status.PARTIAL);
        assertThat(DayQuality.status(day(0, "100", "1650", null), TYPICAL)).as("attiva sotto il 25%").isEqualTo(DayQuality.Status.PARTIAL);
        assertThat(DayQuality.status(day(0, "500", "1400", null), TYPICAL)).as("a riposo sotto l'85%").isEqualTo(DayQuality.Status.PARTIAL);
        assertThat(DayQuality.status(day(0, "80", null, 1), TYPICAL)).isEqualTo(DayQuality.Status.NO_ENERGY);
        assertThat(DayQuality.status(day(0, "80", "900", null), DayQuality.Typical.NONE)).as("senza riferimento conta").isEqualTo(DayQuality.Status.COUNTED);
    }

    @Test
    void thePersonsChoiceWins() {
        HealthDay partial = day(0, "80", "900", 1);
        partial.setExclusion(Boolean.FALSE);
        HealthDay full = day(1, "500", "1700", 15);
        full.setExclusion(Boolean.TRUE);

        assertThat(DayQuality.counts(partial, TYPICAL)).isTrue();
        assertThat(DayQuality.status(partial, TYPICAL)).isEqualTo(DayQuality.Status.INCLUDED_BY_USER);
        assertThat(DayQuality.counts(full, TYPICAL)).isFalse();
        assertThat(DayQuality.status(full, TYPICAL)).isEqualTo(DayQuality.Status.EXCLUDED_BY_USER);
    }
}
