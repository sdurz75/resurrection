package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import org.dual.resurrection.insight.adapter.in.web.ChartSpec.Reference;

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

    /** Punti minimi con un bilancio perche' la linea di tendenza dica qualcosa (con meno e' solo una copia delle barre). */
    private static final int MIN_TREND_POINTS = 5;

    /**
     * Il grafico del bilancio: barre divergenti dallo zero (surplus sopra, deficit sotto, in due toni; i bucket senza bilancio non hanno barra, non sono zero),
     * la tendenza (media mobile centrata di {@code trendRadius} punti per lato, {@code 0} = senza: serve solo con un punto per giorno) e, se c'e', la linea
     * tratteggiata del bilancio medio del periodo. Un solo asse, che include sempre lo zero: apporto e consumo non si disegnano (stanno nel tooltip di ogni
     * punto, {@link Point#label()}); di {@link Point} qui conta solo {@code main}.
     */
    static ChartSpec balance(List<Point> points, int trendRadius, String surplusLabel, String deficitLabel, String trendLabel, Reference average,
                             Locale locale) {
        List<String> labels = new ArrayList<>();
        List<String> tips = new ArrayList<>();
        List<BigDecimal> balances = new ArrayList<>();
        for (Point p : points) {
            labels.add(p.xLabel());
            tips.add(p.label());
            balances.add(p.main());
        }
        List<BigDecimal> surplus = new ArrayList<>();
        List<BigDecimal> deficit = new ArrayList<>();
        for (BigDecimal b : balances) {
            surplus.add(b != null && b.signum() >= 0 ? b : null);
            deficit.add(b != null && b.signum() < 0 ? b : null);
        }
        List<ChartSpec.Series> series = new ArrayList<>();
        addIfAny(series, new ChartSpec.Series("surplus", surplusLabel, "bar", "left", "muted", surplus, false, false));
        addIfAny(series, new ChartSpec.Series("deficit", deficitLabel, "bar", "left", "brand", deficit, false, false));
        if (trendRadius > 0 && balances.stream().filter(v -> v != null).count() >= MIN_TREND_POINTS) {
            // la tendenza prosegue attraverso i giorni senza bilancio: un buco nel diario non deve spezzarla
            series.add(new ChartSpec.Series("trend", trendLabel, "line", "left", "ink", movingAverage(balances, trendRadius), false, true));
        }
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null, series, new ChartSpec.Axis(true, 0, "kcal"), null, average, series.size() > 1);
    }

    private static void addIfAny(List<ChartSpec.Series> series, ChartSpec.Series candidate) {
        if (candidate.values().stream().anyMatch(v -> v != null)) {
            series.add(candidate);
        }
    }

    /** Media mobile centrata di {@code radius} punti per lato, solo dove il punto ha il dato (ai bordi la finestra si accorcia); i buchi non si inventano. */
    static List<BigDecimal> movingAverage(List<BigDecimal> values, int radius) {
        List<BigDecimal> out = new ArrayList<>();
        for (int i = 0; i < values.size(); i++) {
            if (values.get(i) == null) {
                out.add(null);
                continue;
            }
            BigDecimal sum = BigDecimal.ZERO;
            int n = 0;
            for (int j = Math.max(0, i - radius); j <= Math.min(values.size() - 1, i + radius); j++) {
                if (values.get(j) != null) {
                    sum = sum.add(values.get(j));
                    n++;
                }
            }
            out.add(sum.divide(BigDecimal.valueOf(n), 2, RoundingMode.HALF_UP));
        }
        return out;
    }

    static ChartSpec of(List<Point> points, Overlay overlay, String mainLabel, String overlayLabel, Locale locale) {
        return of(points, overlay, mainLabel, overlayLabel, locale, null, null, null);
    }

    /** Come sopra, con le unita' scritte sui numeri dei due assi (kg, cm, kcal...): senza, «400» non dice che cosa misura. */
    static ChartSpec of(List<Point> points, Overlay overlay, String mainLabel, String overlayLabel, Locale locale, String mainUnit, String overlayUnit,
                    String extraLabel) {
        return build(points, overlay, overlayLabel, locale, extraLabel, mains -> new ChartSpec.Series("main", mainLabel, "line", "left", "brand", mains, false, true),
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
            series.add(new ChartSpec.Series("overlay", overlayLabel, bars ? "bar" : "line", "right", bars ? "line" : "muted", overlays, !bars, !bars));
        }
        if (hasOverlay && overlay == Overlay.FLOW && extras.stream().anyMatch(v -> v != null)) {
            series.add(new ChartSpec.Series("extra", extraLabel, "line", "right", "ink", extras, true, false));
        }
        boolean zero = overlay != Overlay.LINE;
        return new ChartSpec(locale.toLanguageTag(), labels, tips, null, series, left,
                hasOverlay ? new ChartSpec.Axis(zero, zero ? 0 : 1, overlayUnit) : null, null, hasOverlay);
    }
}
