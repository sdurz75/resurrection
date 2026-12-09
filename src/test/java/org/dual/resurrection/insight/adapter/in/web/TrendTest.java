package org.dual.resurrection.insight.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** La progressione: media dei periodi PRECEDENTI e geometria con la virgola italiana. */
class TrendTest {

    private static BigDecimal d(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    @Test
    void previousAverageExcludesThePeriodItselfAndSkipsGaps() {
        List<BigDecimal> avg = DashboardController.previousAverages(java.util.Arrays.asList(d("100"), d("200"), null, d("600")));
        assertThat(avg).containsExactly(null, d("100.00"), d("150.00"), d("150.00"));
    }

    @Test
    void periodsEndToday() {
        LocalDate today = LocalDate.of(2026, 11, 29);
        assertThat(DashboardController.periods("day", today, java.time.DayOfWeek.MONDAY, Locale.ITALY)).hasSize(30);
        List<DashboardController.Period> weeks = DashboardController.periods("week", today, java.time.DayOfWeek.MONDAY, Locale.ITALY);
        assertThat(weeks).hasSize(12);
        assertThat(weeks.get(11).from()).isEqualTo(LocalDate.of(2026, 11, 23));
        assertThat(weeks.get(11).to()).isEqualTo(today);
        List<DashboardController.Period> months = DashboardController.periods("month", today, java.time.DayOfWeek.MONDAY, Locale.ITALY);
        assertThat(months.get(0).from()).isEqualTo(LocalDate.of(2025, 12, 1));
        assertThat(months.get(11).to()).isEqualTo(today);
    }

    @Test
    void weeksStartOnTheChosenDay() {
        // domenica 29 novembre 2026: con la domenica come primo giorno la settimana in corso e' solo oggi
        LocalDate today = LocalDate.of(2026, 11, 29);
        List<DashboardController.Period> weeks = DashboardController.periods("week", today, java.time.DayOfWeek.SUNDAY, Locale.ITALY);
        assertThat(weeks.get(11).from()).isEqualTo(today);
        assertThat(weeks.get(10).from()).isEqualTo(LocalDate.of(2026, 11, 22));
        assertThat(weeks.get(10).to()).isEqualTo(LocalDate.of(2026, 11, 28));
    }

    @Test
    void chartHasTheValueLineWithGapsAndTheDashedAverage() {
        ChartSpec c = TrendChart.of(List.of(new TrendChart.Point("1/11", d("1800"), null, "a"), new TrendChart.Point("2/11", null, d("1800"), "b"),
                new TrendChart.Point("3/11", d("2000"), d("1800"), "c")), "Periodo", "Media", Locale.ITALY);

        ChartSpec.Series value = c.series().get(0);
        assertThat(value.spanGaps()).isFalse();
        assertThat(value.values()).containsExactly(d("1800"), null, d("2000"));
        ChartSpec.Series average = c.series().get(1);
        assertThat(average.dashed()).isTrue();
        assertThat(average.spanGaps()).isTrue();
        assertThat(average.values()).containsExactly(null, d("1800"), d("1800"));
        assertThat(c.legend()).isTrue();
    }
}
