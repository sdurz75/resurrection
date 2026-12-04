package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Il grafico a barre di UNA serie (un valore per giorno) con la linea dell'obiettivo, come {@link ChartSpec} (la geometria la fa Chart.js).
 * Un giorno senza registrazioni ({@code value == null}) non ha barra ma ha il suo tooltip; i valori NEGATIVI (il bilancio calorico) scendono sotto lo zero, un
 * solo colore: deficit e surplus non sono «bene» o «male». Ogni barra rimanda al giorno ({@code /?date=...}).
 */
final class BarChart {

    private BarChart() {
    }

    /** Un giorno: {@code value} nullo = non registrato; {@code label} il testo del tooltip, gia' tradotto e formattato. */
    record Point(LocalDate date, BigDecimal value, String label) {
    }

    static ChartSpec of(List<Point> points, BigDecimal reference, String referenceLabel, String seriesLabel, Locale locale) {
        return of(points, reference, referenceLabel, null, null, seriesLabel, locale);
    }

    /** Come sopra, con in piu' la linea tratteggiata della media del periodo ({@code average} nullo = nessuna). */
    static ChartSpec of(List<Point> points, BigDecimal reference, String referenceLabel, BigDecimal average, String averageLabel, String seriesLabel,
                        Locale locale) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        List<String> links = new ArrayList<>();
        List<BigDecimal> values = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.date().getDayOfMonth() + "/" + p.date().getMonthValue());
            tips.add(p.label());
            links.add("/?date=" + p.date());
            values.add(p.value());
        }
        boolean fractions = values.stream().anyMatch(v -> v != null && v.abs().compareTo(BigDecimal.TEN) < 0 && v.stripTrailingZeros().scale() > 0);
        return new ChartSpec(locale.toLanguageTag(), labels, tips, links,
                List.of(new ChartSpec.Series("main", seriesLabel, "bar", "left", "brand", values, false, false, false)),
                new ChartSpec.Axis(true, fractions ? 1 : 0), null, reference == null ? null : new ChartSpec.Reference(reference, referenceLabel), false,
                average == null ? null : new ChartSpec.Reference(average, averageLabel));
    }
}
