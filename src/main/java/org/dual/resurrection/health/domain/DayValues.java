package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * I valori di un giorno letti da un export, gia' aggregati per giorno e convertiti (kcal, kg). {@code null} = la metrica non c'era nel file per quel giorno:
 * l'import non tocca il valore salvato.
 */
public record DayValues(LocalDate date, BigDecimal activeKcal, BigDecimal basalKcal, Integer steps, BigDecimal weightKg, SleepValues sleep,
                        Integer standHours, VitalValues vitals) {

    /** Senza ore in piedi ne' giro vita/cardio (per chi costruisce valori a mano, come i test). */
    public DayValues(LocalDate date, BigDecimal activeKcal, BigDecimal basalKcal, Integer steps, BigDecimal weightKg, SleepValues sleep) {
        this(date, activeKcal, basalKcal, steps, weightKg, sleep, null, null);
    }

    public DayValues(LocalDate date, BigDecimal activeKcal, BigDecimal basalKcal, Integer steps, BigDecimal weightKg, SleepValues sleep,
                     Integer standHours) {
        this(date, activeKcal, basalKcal, steps, weightKg, sleep, standHours, null);
    }
}
