package org.dual.resurrection.intake.port.in;

import java.time.LocalDate;
import java.util.Set;

/**
 * I giorni del diario che la persona corrente ha segnato incompleti (pasti non registrati). Restano nel diario e nelle medie; li ignora solo la
 * calibrazione dell'orologio, che ha bisogno di giorni in cui l'apporto e' tutto.
 */
public interface IIntakeDayFlags {

    /** I giorni segnati incompleti fra {@code from} e {@code to} (compresi). */
    Set<LocalDate> incomplete(LocalDate from, LocalDate to);

    /** Se {@code date} e' segnato incompleto. */
    boolean isIncomplete(LocalDate date);

    /** Segna (o toglie il segno a) un giorno; idempotente. Un giorno nel futuro e' un no-op. */
    void setIncomplete(LocalDate date, boolean incomplete);
}
