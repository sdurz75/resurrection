package org.dual.resurrection.health.adapter.out.autoexport;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.dual.resurrection.health.AutoExportFixtures;
import org.dual.resurrection.health.domain.DayValues;
import org.dual.resurrection.health.domain.HealthExport;
import org.dual.resurrection.health.domain.HealthImportException;
import org.dual.resurrection.health.domain.WorkoutValues;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

/** Il formato di Health Auto Export su un file inventato: somme per giorno, unita' dal file, giorno dall'offset del file, sforzo. */
class AutoExportJsonReaderTest {

    private final AutoExportJsonReader reader = new AutoExportJsonReader(JsonMapper.builder().build());

    private HealthExport read(String json) {
        return reader.read(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void sumsCumulativeMetricsPerDayAndConvertsUnits() {
        HealthExport export = reader.read(AutoExportFixtures.sample());
        Map<LocalDate, DayValues> days = export.days().stream().collect(Collectors.toMap(DayValues::date, Function.identity()));
        DayValues first = days.get(LocalDate.of(2026, 11, 20));
        DayValues second = days.get(LocalDate.of(2026, 11, 21));

        // 418,4 + 836,8 kJ = 1255,2 kJ = 300 kcal; due righe orarie sommate
        assertThat(first.activeKcal()).isEqualByComparingTo("300");
        assertThat(first.basalKcal()).isEqualByComparingTo("1700");
        assertThat(first.steps()).isEqualTo(7500);
        // l'ultima pesata del giorno, 158,73 lb = 72,00 kg
        assertThat(first.weightKg()).isEqualByComparingTo("72.00");
        assertThat(second.activeKcal()).isEqualByComparingTo("500");
        assertThat(second.sleep().totalH()).isEqualByComparingTo("7.25");
        assertThat(second.weightKg()).isNull();
        // ore in piedi: sommate come i passi (un export orario ha una riga per ora)
        assertThat(first.standHours()).isEqualTo(14);
        assertThat(second.standHours()).isEqualTo(2);
        assertThat(export.skippedMetrics()).isEmpty();
    }

    @Test
    void readsOnlyTheWorkoutSummaryAndPrefersTheUsersEffort() {
        Map<String, WorkoutValues> workouts = reader.read(AutoExportFixtures.sample()).workouts().stream()
                .collect(Collectors.toMap(WorkoutValues::externalId, Function.identity()));

        // l'allenamento senza id si scarta
        assertThat(workouts).containsOnlyKeys("W-1", "W-2", "W-3");
        WorkoutValues strength = workouts.get("W-1");
        assertThat(strength.durationMin()).isEqualByComparingTo("45");
        assertThat(strength.activeKcal()).isEqualByComparingTo("300");
        assertThat(strength.effort()).isEqualByComparingTo("7");
        assertThat(strength.effortByUser()).isTrue();
        WorkoutValues walk = workouts.get("W-2");
        assertThat(walk.effort()).isEqualByComparingTo("3");
        assertThat(walk.effortByUser()).isFalse();
        // 3 mi = 4,828 km; a cavallo della mezzanotte resta nel giorno in cui e' cominciato
        assertThat(walk.distanceKm()).isEqualByComparingTo("4.828");
        assertThat(walk.start().toLocalDate()).isEqualTo(LocalDate.of(2026, 11, 21));
        assertThat(workouts.get("W-3").effort()).isNull();
    }

    @Test
    void theDayComesFromTheFilesOwnOffset() {
        HealthExport export = read("""
                {"data": {"metrics": [{"name": "step_count", "units": "count", "data": [{"date": "2026-11-20 23:30:00 -0800", "qty": 100}]}]}}""");

        // alle 23:30 di Los Angeles e' gia' il 21 in Europa: conta il giorno del dispositivo
        assertThat(export.days()).singleElement().satisfies(d -> assertThat(d.date()).isEqualTo(LocalDate.of(2026, 11, 20)));
    }

    @Test
    void anUnknownUnitIsSkippedAndDeclared() {
        HealthExport export = read("""
                {"data": {"metrics": [{"name": "active_energy", "units": "J", "data": [{"date": "2026-11-20 00:00:00 +0100", "qty": 1000}]},
                                      {"name": "weight_body_mass", "units": "st", "data": [{"date": "2026-11-20 00:00:00 +0100", "qty": 11}]}]}}""");

        assertThat(export.days()).isEmpty();
        assertThat(export.skippedMetrics()).containsExactly("active_energy (J)", "weight_body_mass (st)");
    }

    @Test
    void unreadableFilesAreExpectedOutcomes() {
        assertThatThrownBy(() -> read("{\"data\": {\"metrics\": [ {\"name\": ")).isInstanceOf(HealthImportException.class)
                .hasMessage("health.error.malformed");
        assertThatThrownBy(() -> read("{\"other\": 1}")).isInstanceOf(HealthImportException.class).hasMessage("health.error.notAutoExport");
        assertThatThrownBy(() -> read("[1, 2]")).isInstanceOf(HealthImportException.class).hasMessage("health.error.notAutoExport");
    }

    @Test
    void readsWaistAndCardioMetricsWithTheRightDailyAggregation() {
        HealthExport export = read("""
                {"data":{"metrics":[
                 {"name":"waist_circumference","units":"in","data":[{"date":"2026-11-20 08:00:00 +0100","qty":35},{"date":"2026-11-20 20:00:00 +0100","qty":34}]},
                 {"name":"resting_heart_rate","units":"count/min","data":[{"date":"2026-11-20 00:00:00 +0100","qty":60},{"date":"2026-11-20 12:00:00 +0100","qty":62}]},
                 {"name":"heart_rate_variability","units":"ms","data":[{"date":"2026-11-20 00:00:00 +0100","qty":41.26}]},
                 {"name":"vo2_max","units":"ml/(kg·min)","data":[{"date":"2026-11-20 09:00:00 +0100","qty":38.04}]},
                 {"name":"respiratory_rate","units":"count/min","data":[{"date":"2026-11-20 00:00:00 +0100","qty":15}]},
                 {"name":"walking_heart_rate_average","units":"bpm","data":[{"date":"2026-11-20 00:00:00 +0100","qty":99}]}
                ],"workouts":[]}}""");
        var v = export.days().get(0).vitals();

        // ultimo valore del giorno, convertito da pollici: 34 in = 86,36 cm
        assertThat(v.waistCm()).isEqualByComparingTo("86.4");
        // media dei campioni del giorno
        assertThat(v.restingHr()).isEqualByComparingTo("61");
        assertThat(v.hrvMs()).isEqualByComparingTo("41.3");
        assertThat(v.vo2Max()).isEqualByComparingTo("38.0");
        assertThat(v.respRate()).isEqualByComparingTo("15");
        // unita' sconosciuta: saltata e dichiarata, mai interpretata
        assertThat(v.walkingHr()).isNull();
        assertThat(export.skippedMetrics()).containsExactly("walking_heart_rate_average (bpm)");
    }
}
