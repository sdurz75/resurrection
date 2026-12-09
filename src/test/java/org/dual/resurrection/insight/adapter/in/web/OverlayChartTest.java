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
    void theBalanceChartCarriesIntakeAndBurnedLikeWeightAndWaist() {
        List<OverlayChart.Point> points = List.of(new OverlayChart.Point("1/12", new BigDecimal("-200"), new BigDecimal("1900"), "t", new BigDecimal("2100")),
                new OverlayChart.Point("2/12", null, null, "t", null));

        ChartSpec chart = OverlayChart.balance(points, OverlayChart.Overlay.FLOW, "Bilancio (kcal)", "apporto (kcal)", Locale.ITALY, "consumo (kcal)");
        ChartSpec alone = OverlayChart.balance(points, OverlayChart.Overlay.NONE, "Bilancio (kcal)", "apporto (kcal)", Locale.ITALY, "consumo (kcal)");

        assertThat(chart.series()).extracting(ChartSpec.Series::id, ChartSpec.Series::type).containsExactly(tuple("main", "line"), tuple("overlay", "bar"),
                tuple("extra", "line"));
        assertThat(chart.left().zeroBased()).isTrue();
        assertThat(chart.right()).isNotNull();
        assertThat(chart.series().get(0).spanGaps()).isFalse();
        assertThat(alone.series()).extracting(ChartSpec.Series::id).containsExactly("main");
        assertThat(alone.right()).isNull();
    }
}
