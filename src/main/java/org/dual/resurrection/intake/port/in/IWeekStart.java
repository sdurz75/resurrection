package org.dual.resurrection.intake.port.in;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.TemporalAdjusters;

/**
 * Il primo giorno della settimana di chi usa l'app: decide dove comincia la settimana in corso nell'andamento e le settimane del grafico di progressione.
 * Senza una scelta vale {@link #DEFAULT} (lunedi').
 */
public interface IWeekStart {

    DayOfWeek DEFAULT = DayOfWeek.MONDAY;

    /** Il primo giorno della settimana della persona corrente. */
    DayOfWeek firstDay();

    /** Sceglie il primo giorno della settimana della persona corrente. */
    void configure(DayOfWeek day);

    /** Il primo giorno della settimana che contiene {@code day}: {@code day} stesso o il {@code first} precedente. */
    static LocalDate startOfWeek(LocalDate day, DayOfWeek first) {
        return day.with(TemporalAdjusters.previousOrSame(first));
    }
}
