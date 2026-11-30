package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.function.Function;

/**
 * Se un giorno di salute conta nelle statistiche. Un orologio non indossato (o indossato poco) si riconosce cosi', in ordine di affidabilita' (verificato su un
 * export reale: l'energia a riposo Apple la stima anche senza orologio e cala poco):
 * <ul>
 *   <li>meno di {@link #MIN_STAND_HOURS} ore in piedi (le misura solo l'orologio al polso);</li>
 *   <li>energia ATTIVA sotto {@link #MIN_ACTIVE_SHARE} di quella tipica (la mediana della storia recente);</li>
 *   <li>energia A RIPOSO sotto {@link #MIN_BASAL_SHARE} di quella tipica (giorni tagliati, per esempio ai bordi di un export).</li>
 * </ul>
 * Un riferimento tipico serve almeno {@link #MIN_HISTORY} giorni; senza, quel criterio non esclude nulla. La scelta esplicita della persona
 * ({@code HealthDay#getExcluded}) vince sempre.
 */
public final class DayQuality {

    public static final int MIN_STAND_HOURS = 6;
    public static final BigDecimal MIN_ACTIVE_SHARE = new BigDecimal("0.25");
    public static final BigDecimal MIN_BASAL_SHARE = new BigDecimal("0.85");
    public static final int MIN_HISTORY = 7;

    /** I valori tipici della persona: mediane di energia attiva e a riposo; ognuna {@code null} senza storia sufficiente. */
    public record Typical(BigDecimal active, BigDecimal basal) {

        public static final Typical NONE = new Typical(null, null);
    }

    public enum Status {
        /** Conta (decisione automatica). */
        COUNTED,
        /** Esclusa in automatico: orologio poco indossato. */
        PARTIAL,
        /** Inclusa dalla persona. */
        INCLUDED_BY_USER,
        /** Esclusa dalla persona. */
        EXCLUDED_BY_USER,
        /** Senza energia attiva e a riposo: non c'e' nulla da contare. */
        NO_ENERGY
    }

    private DayQuality() {
    }

    /** I valori tipici dai giorni dati (senza quelli esclusi dalla persona). Mediane: un giorno parziale non le trascina. */
    public static Typical typical(List<HealthDay> history) {
        List<HealthDay> usable = history.stream().filter(d -> !Boolean.TRUE.equals(d.getExcluded())).toList();
        return new Typical(median(usable, HealthDay::getActiveKcal), median(usable, HealthDay::getBasalKcal));
    }

    public static Status status(HealthDay day, Typical typical) {
        if (Boolean.TRUE.equals(day.getExcluded())) {
            return Status.EXCLUDED_BY_USER;
        }
        if (day.expenditureKcal() == null) {
            return Status.NO_ENERGY;
        }
        if (Boolean.FALSE.equals(day.getExcluded())) {
            return Status.INCLUDED_BY_USER;
        }
        boolean fewStandHours = day.getStandHours() != null && day.getStandHours() < MIN_STAND_HOURS;
        boolean lowActive = typical.active() != null && day.getActiveKcal().compareTo(typical.active().multiply(MIN_ACTIVE_SHARE)) < 0;
        boolean lowBasal = typical.basal() != null && day.getBasalKcal().compareTo(typical.basal().multiply(MIN_BASAL_SHARE)) < 0;
        return fewStandHours || lowActive || lowBasal ? Status.PARTIAL : Status.COUNTED;
    }

    public static boolean counts(HealthDay day, Typical typical) {
        Status s = status(day, typical);
        return s == Status.COUNTED || s == Status.INCLUDED_BY_USER;
    }

    private static BigDecimal median(List<HealthDay> days, Function<HealthDay, BigDecimal> value) {
        List<BigDecimal> values = days.stream().map(value).filter(v -> v != null).sorted().toList();
        if (values.size() < MIN_HISTORY) {
            return null;
        }
        int mid = values.size() / 2;
        return values.size() % 2 == 1 ? values.get(mid) : values.get(mid - 1).add(values.get(mid)).divide(BigDecimal.valueOf(2), 2, RoundingMode.HALF_UP);
    }
}
