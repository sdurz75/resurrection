package org.dual.resurrection.intake.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalTime;
import java.util.List;
import org.dual.resurrection.intake.domain.DayParts.Part;
import org.junit.jupiter.api.Test;

/** Le fasce orarie delle parti del giorno: confini, ore di registrazione e rifiuto delle configurazioni incoerenti. */
class DayPartsTest {

    private static DayParts parts(String m, String ma, String l, String la, String a, String aa, String e, String ea) {
        return new DayParts(List.of(new Part("morning", LocalTime.parse(m), LocalTime.parse(ma)), new Part("lunch", LocalTime.parse(l), LocalTime.parse(la)),
                new Part("afternoon", LocalTime.parse(a), LocalTime.parse(aa)), new Part("evening", LocalTime.parse(e), LocalTime.parse(ea))));
    }

    @Test
    void standardBandsHaveExactBoundaries() {
        DayParts p = DayParts.standard();
        assertThat(p.partOf(LocalTime.of(0, 0))).isEqualTo("morning");
        assertThat(p.partOf(LocalTime.of(10, 59))).isEqualTo("morning");
        assertThat(p.partOf(LocalTime.of(11, 0))).isEqualTo("lunch");
        assertThat(p.partOf(LocalTime.of(14, 59))).isEqualTo("lunch");
        assertThat(p.partOf(LocalTime.of(15, 0))).isEqualTo("afternoon");
        assertThat(p.partOf(LocalTime.of(18, 59))).isEqualTo("afternoon");
        assertThat(p.partOf(LocalTime.of(19, 0))).isEqualTo("evening");
        assertThat(p.partOf(LocalTime.of(23, 59))).isEqualTo("evening");
    }

    @Test
    void standardRegistrationHoursAreTheHistoricalOnes() {
        DayParts p = DayParts.standard();
        assertThat(p.at("morning")).contains(LocalTime.of(8, 0));
        assertThat(p.at("lunch")).contains(LocalTime.of(13, 0));
        assertThat(p.at("afternoon")).contains(LocalTime.of(17, 0));
        assertThat(p.at("evening")).contains(LocalTime.of(20, 0));
        assertThat(p.start("morning")).contains(LocalTime.of(6, 0));
        assertThat(p.start("lunch")).contains(LocalTime.of(11, 0));
        assertThat(p.at("dinner")).isEmpty();
        assertThat(p.at(null)).isEmpty();
    }

    @Test
    void customBandsMoveTheBoundaries() {
        DayParts p = parts("05:00", "07:30", "12:30", "13:00", "16:00", "17:30", "20:30", "21:00");
        assertThat(p.partOf(LocalTime.of(11, 0))).isEqualTo("morning");
        assertThat(p.partOf(LocalTime.of(12, 29))).isEqualTo("morning");
        assertThat(p.partOf(LocalTime.of(12, 30))).isEqualTo("lunch");
        assertThat(p.partOf(LocalTime.of(19, 0))).isEqualTo("afternoon");
        assertThat(p.partOf(LocalTime.of(20, 30))).isEqualTo("evening");
        assertThat(p.at("evening")).contains(LocalTime.of(21, 0));
    }

    @Test
    void incoherentConfigurationIsRejected() {
        // from non crescenti
        assertThatThrownBy(() -> parts("06:00", "08:00", "15:00", "16:00", "15:00", "17:00", "19:00", "20:00")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("afternoon.from");
        // at fuori dalla propria fascia (pranzo alle 15 = gia' pomeriggio; mattina alle 11 = gia' pranzo)
        assertThatThrownBy(() -> parts("06:00", "08:00", "11:00", "15:00", "15:00", "17:00", "19:00", "20:00")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("lunch.at");
        assertThatThrownBy(() -> parts("06:00", "11:00", "11:00", "13:00", "15:00", "17:00", "19:00", "20:00")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("morning.at");
        // at prima dell'inizio della propria fascia
        assertThatThrownBy(() -> parts("06:00", "08:00", "11:00", "13:00", "15:00", "17:00", "19:00", "18:00")).isInstanceOf(IllegalArgumentException.class).hasMessageContaining("evening.at");
        // chiavi mancanti o fuori ordine
        assertThatThrownBy(() -> new DayParts(List.of())).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DayParts(List.of(new Part("lunch", LocalTime.of(11, 0), LocalTime.of(13, 0)), new Part("morning", LocalTime.of(6, 0), LocalTime.of(8, 0)),
                new Part("afternoon", LocalTime.of(15, 0), LocalTime.of(17, 0)), new Part("evening", LocalTime.of(19, 0), LocalTime.of(20, 0))))).isInstanceOf(IllegalArgumentException.class);
    }
}
