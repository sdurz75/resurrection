package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.goal.domain.GoalTargets;

/** Il nutriente mostrato dal grafico (una serie alla volta) col suo obiettivo; {@code key} e' il valore del parametro {@code metric}. */
enum Metric {
    KCAL("kcal", "kcal"), PROTEIN("protein", "g"), CARBS("carbs", "g"), FAT("fat", "g"), SATFAT("satfat", "g"),
    /** Fibre: dato facoltativo (nullo se nessun cibo del periodo ne ha), con un obiettivo da raggiungere. */
    FIBER("fiber", "g"),
    /** Calorie consumate (Apple Health): solo con dati di Salute nel periodo. */
    BURNED("burned", "kcal"),
    /** Bilancio assunte - consumate: puo' essere negativo. */
    BALANCE("balance", "kcal");

    private final String key;
    private final String unit;

    Metric(String key, String unit) {
        this.key = key;
        this.unit = unit;
    }

    String key() {
        return key;
    }

    String unit() {
        return unit;
    }

    /** La chiave del bundle col nome del nutriente. */
    String labelKey() {
        return "dashboard.metric." + key;
    }

    /** Il valore di un nutriente del diario; {@code null} per le metriche che vengono da Salute. */
    BigDecimal of(Nutrients n) {
        return switch (this) {
            case KCAL -> n.kcal();
            case PROTEIN -> n.protein();
            case CARBS -> n.carbs();
            case FAT -> n.fat();
            case SATFAT -> n.satFat();
            case FIBER -> n.fiber();
            case BURNED, BALANCE -> null;
        };
    }

    /** Grassi e grassi saturi hanno un tetto da non superare, non un obiettivo da raggiungere. */
    boolean isCap() {
        return this == FAT || this == SATFAT;
    }

    boolean fromHealth() {
        return this == BURNED || this == BALANCE;
    }

    BigDecimal goal(GoalTargets g) {
        return switch (this) {
            case KCAL -> g.kcal();
            case PROTEIN -> g.protein();
            case CARBS -> g.carbs();
            case FAT -> g.fat();
            case SATFAT -> g.satFatMax();
            case FIBER -> g.fiber();
            case BURNED, BALANCE -> null;
        };
    }

    static Metric parse(String key) {
        for (Metric m : values()) {
            if (m.key.equalsIgnoreCase(key == null ? "" : key.strip())) {
                return m;
            }
        }
        return KCAL;
    }
}
