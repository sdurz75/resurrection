package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * Il grafico con una serie PRINCIPALE (linea piena, asse sinistro) e, se c'e', una di CONFRONTO (asse destro, altra unita'), come {@link ChartSpec}.
 * <ul>
 *   <li>la principale ha una scala che si adatta ai dati (NON da zero: due chili su 80 sarebbero una riga piatta) e i punti noti sono COLLEGATI attraverso i
 *       buchi (il peso si misura ogni tanto);</li>
 *   <li>il confronto e' a barre tenui ({@link Overlay#BARS}, scala da zero: l'apporto calorico) o a linea tratteggiata ({@link Overlay#LINE}); un bucket senza
 *       valore non ha barra: «non registrato» non e' zero.</li>
 * </ul>
 */
final class OverlayChart {

    /** {@code FLOW}: barre (apporto) + linea tratteggiata (consumo) sullo stesso asse destro (ognuna puo' mancare). */
    enum Overlay { NONE, BARS, LINE, FLOW }

    private OverlayChart() {
    }

    /** Un bucket (un giorno o una settimana): {@code main}/{@code overlay} nulli = nessun dato; {@code label} e' il tooltip, gia' tradotto. */
    record Point(String xLabel, BigDecimal main, BigDecimal overlay, String label, BigDecimal extra) {

        Point(String xLabel, BigDecimal main, BigDecimal overlay, String label) {
            this(xLabel, main, overlay, label, null);
        }
    }

    /**
     * Il grafico del bilancio: la principale e' il bilancio (linea col segno, asse sinistro che include sempre lo zero: sopra surplus, sotto deficit; i
     * giorni senza bilancio restano buchi, non si uniscono) e il confronto e' quello di peso e giro vita (apporto a barre, consumo tratteggiato, asse destro).
     */
    static ChartSpec balance(List<Point> points, Overlay overlay, String label, String overlayLabel, Locale locale, String extraLabel) {
        return build(points, overlay, overlayLabel, locale, extraLabel, mains -> new ChartSpec.Series("main", label, "line", "left", "brand", mains, false, true, false),
                new ChartSpec.Axis(true, 0, "kcal"), "kcal");
    }

    static ChartSpec of(List<Point> points, Overlay overlay, String mainLabel, String overlayLabel, Locale locale) {
        return of(points, overlay, mainLabel, overlayLabel, locale, null, null, null);
    }

    /** Come sopra, con le unita' scritte sui numeri dei due assi (kg, cm, kcal...): senza, «400» non dice che cosa misura. */
    static ChartSpec of(List<Point> points, Overlay overlay, String mainLabel, String overlayLabel, Locale locale, String mainUnit, String overlayUnit,
                    String extraLabel) {
        return build(points, overlay, overlayLabel, locale, extraLabel, mains -> new ChartSpec.Series("main", mainLabel, "line", "left", "brand", mains, false, true, true),
                new ChartSpec.Axis(false, 1, mainUnit), overlayUnit);
    }

    private static ChartSpec build(List<Point> points, Overlay overlay, String overlayLabel, Locale locale, String extraLabel,
                                   Function<List<BigDecimal>, ChartSpec.Series> mainSeries, ChartSpec.Axis left, String overlayUnit) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        List<BigDecimal> mains = new ArrayList<>();
        List<BigDecimal> overlays = new ArrayList<>();
        List<BigDecimal> extras = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.xLabel());
            tips.add(p.label());
            mains.add(p.main());
            overlays.add(p.overlay());
            extras.add(p.extra());
        }
        boolean hasOverlay = overlay != Overlay.NONE
                && (overlays.stream().anyMatch(v -> v != null) || overlay == Overlay.FLOW && extras.stream().anyMatch(v -> v != null));
        List<ChartSpec.Series> series = new ArrayList<>();
        series.add(mainSeries.apply(mains));
        if (hasOverlay && (overlay != Overlay.FLOW || overlays.stream().anyMatch(v -> v != null))) {
            boolean bars = overlay != Overlay.LINE;
            series.add(new ChartSpec.Series("overlay", overlayLabel, bars ? "bar" : "line", "right", bars ? "line" : "muted", overlays, !bars, false, !bars));
        }
        if (hasOverlay && overlay == Overlay.FLOW && extras.stream().anyMatch(v -> v != null)) {
            series.add(new ChartSpec.Series("extra", extraLabel, "line", "right", "ink", extras, true, false, false));
        }
        boolean zero = overlay != Overlay.LINE;
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null, series, left,
                hasOverlay ? new ChartSpec.Axis(zero, zero ? 0 : 1, overlayUnit) : null, null, hasOverlay);
    }
}
