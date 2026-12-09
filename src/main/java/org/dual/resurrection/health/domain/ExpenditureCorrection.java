package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;

/**
 * Il fattore con cui moltiplicare il consumo dell'orologio di un giorno ({@code WatchCalibration}); {@code null} = nessuna correzione (il consumo resta
 * quello dell'orologio). {@link #RAW} non corregge mai.
 */
@FunctionalInterface
public interface ExpenditureCorrection {

    ExpenditureCorrection RAW = date -> null;

    BigDecimal factorOn(LocalDate date);

    /** Il consumo corretto ({@code null} resta {@code null}). */
    default BigDecimal apply(LocalDate date, BigDecimal kcal) {
        BigDecimal factor = kcal == null ? null : factorOn(date);
        return factor == null ? kcal : kcal.multiply(factor).setScale(2, RoundingMode.HALF_UP);
    }
}
