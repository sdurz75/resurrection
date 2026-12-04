package org.dual.resurrection.insight.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Il grafico a barre: un valore per giorno, buchi che restano buchi, riferimento, link al giorno, valori negativi. */
class BarChartTest {

    private static List<BarChart.Point> days(String... values) {
        List<BarChart.Point> points = new ArrayList<>();
        LocalDate start = LocalDate.of(2026, 11, 1);
        for (int i = 0; i < values.length; i++) {
            points.add(new BarChart.Point(start.plusDays(i), values[i] == null ? null : new BigDecimal(values[i]), "giorno " + i));
        }
        return points;
    }

    @Test
    void oneBarSeriesWithGapsLinksAndTheGoal() {
        ChartSpec c = BarChart.of(days("1850.5", null, "2210", "0"), new BigDecimal("2000"), "obiettivo 2.000", "Calorie", Locale.ITALY);

        assertThat(c.series()).hasSize(1);
        ChartSpec.Series s = c.series().get(0);
        assertThat(s.type()).isEqualTo("bar");
        assertThat(s.values()).containsExactly(new BigDecimal("1850.5"), null, new BigDecimal("2210"), BigDecimal.ZERO);
        assertThat(c.labels()).containsExactly("1/11", "2/11", "3/11", "4/11");
        assertThat(c.links()).containsExactly("/?date=2026-11-01", "/?date=2026-11-02", "/?date=2026-11-03", "/?date=2026-11-04");
        assertThat(c.tips()).containsExactly("giorno 0", "giorno 1", "giorno 2", "giorno 3");
        assertThat(c.reference().value()).isEqualByComparingTo("2000");
        assertThat(c.reference().label()).isEqualTo("obiettivo 2.000");
        assertThat(c.left().zeroBased()).isTrue();
        assertThat(c.locale()).isEqualTo("it-IT");
    }

    @Test
    void withoutGoalAndWithSmallFractionsTheAxisShowsOneDecimal() {
        ChartSpec c = BarChart.of(days("7", "6.5", "5"), null, null, "Grassi", Locale.ITALY);

        assertThat(c.reference()).isNull();
        assertThat(c.left().decimals()).isEqualTo(1);
        assertThat(BarChart.of(days("1200"), null, null, "x", Locale.ITALY).left().decimals()).isZero();
    }

    @Test
    void anEmptySeriesAndNegativeValuesAreKept() {
        assertThat(BarChart.of(days(null, null, null), null, null, "x", Locale.ITALY).hasData("main")).isFalse();
        ChartSpec balance = BarChart.of(days("350", "-420.5", null), null, null, "Bilancio", Locale.ITALY);
        assertThat(balance.series().get(0).values()).containsExactly(new BigDecimal("350"), new BigDecimal("-420.5"), null);
    }

    @Test
    void theAverageIsADashedReferenceBesideTheGoal() {
        ChartSpec c = BarChart.of(days("1800", "2200"), new BigDecimal("2000"), "obiettivo", new BigDecimal("2000"), "media 2.000", "Calorie", Locale.ITALY);
        assertThat(c.average().value()).isEqualByComparingTo("2000");
        assertThat(c.average().label()).isEqualTo("media 2.000");
        assertThat(c.json()).contains("\"average\"");
        assertThat(BarChart.of(days("1"), null, null, "x", Locale.ITALY).average()).isNull();
    }
}
