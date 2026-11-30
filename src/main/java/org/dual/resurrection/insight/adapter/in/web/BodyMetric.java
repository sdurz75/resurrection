package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import java.util.function.Function;
import org.dual.resurrection.health.domain.HealthDay;

/** Una metrica di salute da guardare nel tempo: peso e giro vita (corpo) e le cinque cardio-respiratorie; {@code key} e' il parametro {@code metric}. */
enum BodyMetric {
    WEIGHT("weight", "kg", HealthDay::getWeightKg), WAIST("waist", "cm", HealthDay::getWaistCm),
    RESTING("resting", "bpm", HealthDay::getRestingHr), WALKING("walking", "bpm", HealthDay::getWalkingHr), HRV("hrv", "ms", HealthDay::getHrvMs),
    VO2("vo2", "ml/(kg·min)", HealthDay::getVo2Max), RESP("resp", "/min", HealthDay::getRespRate);

    private final String key;
    private final String unit;
    private final Function<HealthDay, BigDecimal> getter;

    BodyMetric(String key, String unit, Function<HealthDay, BigDecimal> getter) {
        this.key = key;
        this.unit = unit;
        this.getter = getter;
    }

    String key() {
        return key;
    }

    String unit() {
        return unit;
    }

    String labelKey() {
        return "body.metric." + key;
    }

    BigDecimal of(HealthDay d) {
        return getter.apply(d);
    }

    boolean cardio() {
        return this != WEIGHT && this != WAIST;
    }

    static BodyMetric parseCardio(String key) {
        for (BodyMetric m : values()) {
            if (m.cardio() && m.key.equalsIgnoreCase(key == null ? "" : key.strip())) {
                return m;
            }
        }
        return RESTING;
    }
}
