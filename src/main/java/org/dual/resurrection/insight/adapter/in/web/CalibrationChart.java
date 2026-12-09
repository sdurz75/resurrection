package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Il fattore di correzione dell'orologio nel tempo, come {@link ChartSpec}: la linea piena e' la stima della finestra che finisce in quel giorno, le due
 * tratteggiate attenuate la sua banda al 95%, la linea di riferimento 1 l'orologio senza errore. Un giorno senza stima e' un buco (non 1: «non stimato» non e'
 * «nessun errore»). Asse adattato ai dati (il fattore sta attorno a 1, partire da zero lo appiattirebbe).
 */
final class CalibrationChart {

    private CalibrationChart() {
    }

    /** Un giorno: {@code factor}, {@code low}, {@code high} nulli = nessuna stima. */
    record Point(String xLabel, BigDecimal factor, BigDecimal low, BigDecimal high, String label) {
    }

    static ChartSpec of(List<Point> points, String factorLabel, String bandLabel, String referenceLabel, Locale locale) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        List<BigDecimal> factors = new ArrayList<>();
        List<BigDecimal> lows = new ArrayList<>();
        List<BigDecimal> highs = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.xLabel());
            tips.add(p.label());
            factors.add(p.factor());
            lows.add(p.low());
            highs.add(p.high());
        }
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null,
                List.of(new ChartSpec.Series("factor", factorLabel, "line", "left", "brand", factors, false, false, false),
                        new ChartSpec.Series("low", bandLabel, "line", "left", "muted", lows, true, false, false),
                        new ChartSpec.Series("high", bandLabel, "line", "left", "muted", highs, true, false, false)),
                new ChartSpec.Axis(false, 2), null, new ChartSpec.Reference(BigDecimal.ONE, referenceLabel), true);
    }
}
