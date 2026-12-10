package org.dual.resurrection.insight.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;
import org.junit.jupiter.api.Test;

/** La media mobile del consumo nella finestra a 90 giorni: centrata, senza inventare i giorni che mancano. */
class BodySmoothingTest {

    private static final LocalDate D0 = LocalDate.of(2026, 1, 10);

    private static Function<LocalDate, BigDecimal> series(Map<LocalDate, BigDecimal> m) {
        return m::get;
    }

    @Test
    void averagesTheFiveDaysAroundTheDayAndSkipsMissingOnes() {
        Map<LocalDate, BigDecimal> raw = new HashMap<>();
        raw.put(D0.minusDays(2), new BigDecimal("2000"));
        raw.put(D0.minusDays(1), new BigDecimal("2200"));
        raw.put(D0, new BigDecimal("3000"));
        raw.put(D0.plusDays(2), new BigDecimal("2400"));

        BigDecimal v = BodyController.smoothed(series(raw), 2).apply(D0);

        assertThat(v).isEqualByComparingTo("2400"); // (2000 + 2200 + 3000 + 2400) / 4: il giorno +1 manca e non conta
    }

    @Test
    void aDayWithoutValueStaysAGapEvenIfItsNeighboursHaveOne() {
        Map<LocalDate, BigDecimal> raw = new HashMap<>();
        raw.put(D0.minusDays(1), new BigDecimal("2000"));
        raw.put(D0.plusDays(1), new BigDecimal("2200"));

        assertThat(BodyController.smoothed(series(raw), 2).apply(D0)).isNull();
    }

    @Test
    void radiusZeroLeavesTheRawValue() {
        Map<LocalDate, BigDecimal> raw = Map.of(D0, new BigDecimal("2500"), D0.plusDays(1), new BigDecimal("2900"));

        assertThat(BodyController.smoothed(series(raw), 0).apply(D0)).isEqualByComparingTo("2500");
    }
}
