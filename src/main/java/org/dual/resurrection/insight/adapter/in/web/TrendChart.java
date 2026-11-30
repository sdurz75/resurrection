package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Il grafico a linee di UNA serie per periodo (giorno, settimana o mese), come {@link ChartSpec}: la linea PIENA e' il valore del periodo (media per giorno
 * registrato), la TRATTEGGIATA la media dei periodi PRECEDENTI a ognuno (il periodo stesso non entra), cosi' si vede se si e' sopra o sotto la propria media
 * storica. Un periodo senza registrazioni spezza la linea piena e non ha punto; la tratteggiata prosegue (la media storica resta valida).
 */
final class TrendChart {

    private TrendChart() {
    }

    /** Un periodo: {@code value} nullo = nessuna registrazione; {@code average} nullo = nessun periodo precedente con dati. */
    record Point(String xLabel, BigDecimal value, BigDecimal average, String label) {
    }

    static ChartSpec of(List<Point> points, String valueLabel, String averageLabel, Locale locale) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        List<BigDecimal> values = new ArrayList<>();
        List<BigDecimal> averages = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.xLabel());
            tips.add(p.label());
            values.add(p.value());
            averages.add(p.average());
        }
        boolean fractions = values.stream().anyMatch(v -> v != null && v.abs().compareTo(BigDecimal.TEN) < 0 && v.stripTrailingZeros().scale() > 0);
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null,
                List.of(new ChartSpec.Series("main", valueLabel, "line", "left", "brand", values, false, true, false),
                        new ChartSpec.Series("average", averageLabel, "line", "left", "ink", averages, true, false, true)),
                new ChartSpec.Axis(true, fractions ? 1 : 0), null, null, true);
    }
}
