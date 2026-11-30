package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.text.NumberFormat;
import java.util.Locale;

/** Numeri da MOSTRARE, nella lingua di chi legge (mai per le coordinate o il JSON dei grafici: quelli sono di {@code ChartSpec}). */
final class Numbers {

    private Numbers() {
    }

    static String kcal(BigDecimal value, Locale locale) {
        return value == null ? "—" : NumberFormat.getIntegerInstance(locale).format(value.setScale(0, RoundingMode.HALF_UP));
    }

    static String grams(BigDecimal value, Locale locale) {
        if (value == null) {
            return "—";
        }
        NumberFormat f = NumberFormat.getNumberInstance(locale);
        f.setMaximumFractionDigits(1);
        f.setMinimumFractionDigits(0);
        return f.format(value.setScale(1, RoundingMode.HALF_UP));
    }

    static String of(Metric metric, BigDecimal value, Locale locale) {
        return metric == Metric.KCAL ? kcal(value, locale) : grams(value, locale);
    }

    /** Lo scarto percentuale di {@code value} da {@code goal}, con segno («+8%», «-12%»). */
    static String delta(BigDecimal value, BigDecimal goal) {
        long pct = value.subtract(goal).multiply(BigDecimal.valueOf(100)).divide(goal, 0, RoundingMode.HALF_UP).longValue();
        return (pct > 0 ? "+" : "") + pct + "%";
    }
}
