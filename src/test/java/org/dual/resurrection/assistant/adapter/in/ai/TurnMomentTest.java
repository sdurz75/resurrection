package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.junit.jupiter.api.Test;

/** Giorno e orario li dice il modello in forma locale; l'istante lo calcola il codice nel fuso dell'app. */
class TurnMomentTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
    private static final Instant NOW = TODAY.atTime(15, 0).atZone(ROME).toInstant();

    @Test
    void todayWithoutTimeIsNow() {
        assertThat(TurnMoment.resolve(null, null, TODAY, ROME, NOW)).isNull();
        assertThat(TurnMoment.resolve("today", "", TODAY, ROME, NOW)).isNull();
    }

    @Test
    void yesterdayEveningIsConvertedInTheAppZone() {
        assertThat(TurnMoment.resolve("yesterday", "20:00", TODAY, ROME, NOW)).isEqualTo(LocalDate.of(2026, 11, 25).atTime(20, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("2026-11-20", null, TODAY, ROME, NOW)).isEqualTo(LocalDate.of(2026, 11, 20).atTime(12, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("today", "8:30", TODAY, ROME, NOW)).isEqualTo(TODAY.atTime(8, 30).atZone(ROME).toInstant());
    }

    @Test
    void partsOfTheDayStandInForAnExactTime() {
        assertThat(TurnMoment.resolve("today", "now", TODAY, ROME, NOW)).isNull();
        assertThat(TurnMoment.resolve("today", "Lunch", TODAY, ROME, NOW)).isEqualTo(TODAY.atTime(13, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve(null, "evening", TODAY, ROME, NOW)).isEqualTo(TODAY.atTime(20, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("yesterday", "morning", TODAY, ROME, NOW)).isEqualTo(TODAY.minusDays(1).atTime(8, 0).atZone(ROME).toInstant());
    }

    @Test
    void futureAndMalformedMomentsAreRefused() {
        assertThatThrownBy(() -> TurnMoment.resolve("2026-11-27", null, TODAY, ROME, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("today", "21:00", TODAY, ROME, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("ieri", null, TODAY, ROME, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("today", "dopo cena", TODAY, ROME, NOW)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("2026-01-01", null, TODAY, ROME, NOW)).isInstanceOf(IllegalArgumentException.class);
    }
}
