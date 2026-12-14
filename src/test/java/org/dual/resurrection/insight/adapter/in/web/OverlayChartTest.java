package org.dual.resurrection.insight.adapter.in.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.math.BigDecimal;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.junit.jupiter.api.Test;

/** Il grafico con confronto: asse principale NON da zero, buchi collegati, confronto a barre da zero e solo se c'e' il dato. */
class OverlayChartTest {

    private static BigDecimal d(String v) {
        return v == null ? null : new BigDecimal(v);
    }

    private static OverlayChart.Point p(String main, String over) {
        return new OverlayChart.Point("x", d(main), d(over), "t");
    }

    @Test
    void theMainAxisIsNotZeroBasedGapsAreBridgedAndTheOverlayIsBarsOnTheRight() {
        List<OverlayChart.Point> pts = Arrays.asList(p("80.0", "2000"), p(null, null), p(null, "1800"), p("81.0", null));
        ChartSpec c = OverlayChart.of(pts, OverlayChart.Overlay.BARS, "Peso (kg)", "kcal", Locale.ITALY);

        assertThat(c.left().zeroBased()).isFalse();
        ChartSpec.Series main = c.series().get(0);
        assertThat(main.type()).isEqualTo("line");
        assertThat(main.spanGaps()).isTrue();
        assertThat(main.values()).containsExactly(d("80.0"), null, null, d("81.0"));
        ChartSpec.Series overlay = c.series().get(1);
        assertThat(overlay.type()).isEqualTo("bar");
        assertThat(overlay.axis()).isEqualTo("right");
        assertThat(overlay.values()).containsExactly(d("2000"), null, d("1800"), null);
        assertThat(c.right().zeroBased()).isTrue();
        assertThat(c.hasAxis("right")).isTrue();
        assertThat(c.tips()).hasSize(4);
    }

    @Test
    void withoutOverlayDataThereIsNoRightAxis() {
        ChartSpec c = OverlayChart.of(List.of(p("90.0", null), p("90.0", null)), OverlayChart.Overlay.BARS, "Peso", "kcal", Locale.ITALY);

        assertThat(c.hasAxis("right")).isFalse();
        assertThat(c.right()).isNull();
        assertThat(c.series()).hasSize(1);
        assertThat(c.hasData("main")).isTrue();
    }

    @Test
    void aLineOverlayIsDashedAndAnEmptySeriesDoesNotBreak() {
        ChartSpec c = OverlayChart.of(List.of(p(null, "80"), p(null, null)), OverlayChart.Overlay.LINE, "Fc", "Peso", Locale.ITALY);

        assertThat(c.hasData("main")).isFalse();
        assertThat(c.series().get(1).dashed()).isTrue();
        assertThat(c.json()).contains("\"values\":[null,null]");
    }

    @Test
    void theBalanceChartIsDivergingBarsWithTrendAndAverage() {
        List<OverlayChart.Point> points = new java.util.ArrayList<>();
        for (int i = 0; i < 8; i++) {
            points.add(new OverlayChart.Point(i + "/12", i == 3 ? null : new BigDecimal(i % 2 == 0 ? "-300" : "200"), null, "t" + i));
        }
        ChartSpec.Reference average = new ChartSpec.Reference(new BigDecimal("-80"), "media -80");

        ChartSpec chart = OverlayChart.balance(points, 3, "Surplus", "Deficit", "Tendenza", average, Locale.ITALY);

        assertThat(chart.series()).extracting(ChartSpec.Series::id, ChartSpec.Series::type).containsExactly(tuple("surplus", "bar"), tuple("deficit", "bar"),
                tuple("trend", "line"));
        // un bucket senza bilancio non ha barra in nessuna delle due serie (non e' zero) e la tendenza non lo inventa
        assertThat(chart.series().get(0).values().get(3)).isNull();
        assertThat(chart.series().get(1).values().get(3)).isNull();
        assertThat(chart.series().get(2).values().get(3)).isNull();
        assertThat(chart.series().get(0).values().get(1)).isEqualByComparingTo("200");
        assertThat(chart.series().get(1).values().get(0)).isEqualByComparingTo("-300");
        assertThat(chart.series().get(2).spanGaps()).isTrue();
        assertThat(chart.left().zeroBased()).isTrue();
        assertThat(chart.right()).isNull();
        assertThat(chart.reference()).isEqualTo(average);
        assertThat(chart.tips()).hasSize(8);
    }

    @Test
    void theBalanceTrendIsSkippedOnWeeklyPointsAndOnFewDays() {
        List<OverlayChart.Point> few = List.of(new OverlayChart.Point("1/12", new BigDecimal("-100"), null, "t"), new OverlayChart.Point("2/12", null, null, "t"));

        ChartSpec weekly = OverlayChart.balance(few, 0, "Surplus", "Deficit", "Tendenza", null, Locale.ITALY);
        ChartSpec daily = OverlayChart.balance(few, 3, "Surplus", "Deficit", "Tendenza", null, Locale.ITALY);

        assertThat(weekly.series()).extracting(ChartSpec.Series::id).containsExactly("deficit");
        assertThat(daily.series()).extracting(ChartSpec.Series::id).containsExactly("deficit");
        assertThat(daily.reference()).isNull();
        assertThat(OverlayChart.balance(List.of(new OverlayChart.Point("1/12", null, null, "t")), 3, "S", "D", "T", null, Locale.ITALY).hasData("deficit"))
                .isFalse();
    }

    @Test
    void theMovingAverageIsCenteredShrinksAtTheEdgesAndKeepsHoles() {
        List<BigDecimal> avg = OverlayChart.movingAverage(java.util.Arrays.asList(new BigDecimal("10"), new BigDecimal("20"), null, new BigDecimal("40")), 1);

        assertThat(avg.get(0)).isEqualByComparingTo("15");
        assertThat(avg.get(1)).isEqualByComparingTo("15");
        assertThat(avg.get(2)).isNull();
        assertThat(avg.get(3)).isEqualByComparingTo("40");
    }
}
