package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * I grafici del carico di allenamento, come {@link ChartSpec}: il carico (sforzo per minuti) sull'asse sinistro e, sull'asse destro, la linea TRATTEGGIATA del
 * consumo calorico medio del periodo (piatta: e' una media, non cambia da un punto all'altro; senza consumo nei dati di salute non c'e'). Un punto senza
 * carico noto ({@code null}: prima del primo allenamento importato) e' un buco, non uno zero.
 * <ul>
 *   <li>{@link #bars}: il carico del bucket (un giorno, o la media al giorno di una settimana) a barre;</li>
 *   <li>{@link #rolling}: la media giornaliera degli ultimi 7 e 28 giorni a linee (le due della stima del carico).</li>
 * </ul>
 */
final class LoadChart {

    private LoadChart() {
    }

    /** Un punto: i valori nulli sono buchi; {@code label} e' il tooltip gia' tradotto. */
    record Point(String xLabel, BigDecimal value, BigDecimal chronic, String label) {
    }

    static ChartSpec bars(List<Point> points, String loadLabel, BigDecimal burned, String burnedLabel, Locale locale) {
        List<ChartSpec.Series> series = new ArrayList<>();
        series.add(new ChartSpec.Series("main", loadLabel, "bar", "left", "brand", values(points, false), false, false, false));
        return build(points, series, burned, burnedLabel, locale);
    }

    static ChartSpec rolling(List<Point> points, String acuteLabel, String chronicLabel, BigDecimal burned, String burnedLabel, Locale locale) {
        List<ChartSpec.Series> series = new ArrayList<>();
        series.add(new ChartSpec.Series("main", acuteLabel, "line", "left", "brand", values(points, false), false, false, false));
        series.add(new ChartSpec.Series("chronic", chronicLabel, "line", "left", "muted", values(points, true), false, false, false));
        return build(points, series, burned, burnedLabel, locale);
    }

    private static ChartSpec build(List<Point> points, List<ChartSpec.Series> series, BigDecimal burned, String burnedLabel, Locale locale) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.xLabel());
            tips.add(p.label());
        }
        if (burned != null) {
            series.add(new ChartSpec.Series("burned", burnedLabel, "line", "right", "ink", Collections.nCopies(points.size(), burned), true, false, true));
        }
        boolean fractions = series.stream().filter(s -> !s.id().equals("burned")).flatMap(s -> s.values().stream())
                .anyMatch(v -> v != null && v.abs().compareTo(BigDecimal.TEN) < 0 && v.stripTrailingZeros().scale() > 0);
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null, series, new ChartSpec.Axis(true, fractions ? 1 : 0),
                burned == null ? null : new ChartSpec.Axis(true, 0, "kcal"), null, burned != null || series.size() > 1);
    }

    private static List<BigDecimal> values(List<Point> points, boolean chronic) {
        List<BigDecimal> out = new ArrayList<>();
        for (Point p : points) {
            out.add(chronic ? p.chronic() : p.value());
        }
        return out;
    }
}
