package org.dual.resurrection.assistant.adapter.in.ai;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.dual.resurrection.intake.domain.DayParts;
import org.junit.jupiter.api.Test;

/** Giorno e orario li dice il modello in forma locale; l'istante lo calcola il codice nel fuso dell'app. */
class TurnMomentTest {

    private static final ZoneId ROME = ZoneId.of("Europe/Rome");
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
    private static final DayParts PARTS = DayParts.standard();
    private static final Instant NOW = TODAY.atTime(15, 0).atZone(ROME).toInstant();

    @Test
    void todayWithoutTimeIsNow() {
        assertThat(TurnMoment.resolve(null, null, TODAY, ROME, NOW, PARTS)).isNull();
        assertThat(TurnMoment.resolve("today", "", TODAY, ROME, NOW, PARTS)).isNull();
    }

    @Test
    void yesterdayEveningIsConvertedInTheAppZone() {
        assertThat(TurnMoment.resolve("yesterday", "20:00", TODAY, ROME, NOW, PARTS)).isEqualTo(LocalDate.of(2026, 11, 25).atTime(20, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("2026-11-20", null, TODAY, ROME, NOW, PARTS)).isEqualTo(LocalDate.of(2026, 11, 20).atTime(12, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("today", "8:30", TODAY, ROME, NOW, PARTS)).isEqualTo(TODAY.atTime(8, 30).atZone(ROME).toInstant());
    }

    @Test
    void partsOfTheDayStandInForAnExactTime() {
        assertThat(TurnMoment.resolve("today", "now", TODAY, ROME, NOW, PARTS)).isNull();
        assertThat(TurnMoment.resolve("today", "Lunch", TODAY, ROME, NOW, PARTS)).isEqualTo(TODAY.atTime(13, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve(null, "evening", TODAY, ROME, NOW, PARTS)).isEqualTo(TODAY.atTime(20, 0).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("yesterday", "morning", TODAY, ROME, NOW, PARTS)).isEqualTo(TODAY.minusDays(1).atTime(8, 0).atZone(ROME).toInstant());
    }

    @Test
    void futureAndMalformedMomentsAreRefused() {
        assertThatThrownBy(() -> TurnMoment.resolve("2026-11-27", null, TODAY, ROME, NOW, PARTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("today", "21:00", TODAY, ROME, NOW, PARTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("ieri", null, TODAY, ROME, NOW, PARTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("today", "dopo cena", TODAY, ROME, NOW, PARTS)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.resolve("2026-01-01", null, TODAY, ROME, NOW, PARTS)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void readingHasNoLowerBoundButNeverTheFuture() {
        assertThat(TurnMoment.readDay("2026-07-01", TODAY)).isEqualTo(LocalDate.of(2026, 7, 1));
        assertThat(TurnMoment.readDay("yesterday", TODAY)).isEqualTo(TODAY.minusDays(1));
        assertThat(TurnMoment.readDay(null, TODAY)).isEqualTo(TODAY);
        assertThatThrownBy(() -> TurnMoment.readDay(TODAY.plusDays(1).toString(), TODAY)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> TurnMoment.readDay("ieri", TODAY)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void partsUseTheConfiguredRegistrationHours() {
        DayParts custom = new DayParts(java.util.List.of(new DayParts.Part("morning", java.time.LocalTime.of(5, 0), java.time.LocalTime.of(7, 30)),
                new DayParts.Part("lunch", java.time.LocalTime.of(12, 0), java.time.LocalTime.of(12, 30)), new DayParts.Part("afternoon", java.time.LocalTime.of(16, 0), java.time.LocalTime.of(16, 30)),
                new DayParts.Part("evening", java.time.LocalTime.of(20, 0), java.time.LocalTime.of(21, 15))));
        assertThat(TurnMoment.resolve("yesterday", "morning", TODAY, ROME, NOW, custom)).isEqualTo(TODAY.minusDays(1).atTime(7, 30).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("yesterday", "lunch", TODAY, ROME, NOW, custom)).isEqualTo(TODAY.minusDays(1).atTime(12, 30).atZone(ROME).toInstant());
        assertThat(TurnMoment.resolve("today", "evening", TODAY, ROME, NOW, custom)).isEqualTo(TODAY.atTime(21, 15).atZone(ROME).toInstant());
    }
}
