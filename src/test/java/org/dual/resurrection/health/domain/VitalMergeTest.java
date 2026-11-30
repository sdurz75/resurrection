package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Un import scrive solo le metriche presenti: un file coi soli passi non cancella giro vita e cardio. */
class VitalMergeTest {

    @Test
    void anImportWithoutVitalsKeepsTheStoredOnes() {
        LocalDate date = LocalDate.of(2026, 11, 20);
        HealthDay day = new HealthDay("local", date);
        day.merge(new DayValues(date, null, null, null, null, null, null, new VitalValues(new BigDecimal("90.0"), new BigDecimal("60"), null, null, null, null)));
        day.merge(new DayValues(date, null, null, 5000, null, null));
        day.merge(new DayValues(date, null, null, null, null, null, null, new VitalValues(null, new BigDecimal("58"), null, null, null, null)));

        assertThat(day.getWaistCm()).isEqualByComparingTo("90.0");
        assertThat(day.getRestingHr()).isEqualByComparingTo("58");
        assertThat(day.getSteps()).isEqualTo(5000);
    }
}
