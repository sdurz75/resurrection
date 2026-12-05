package org.dual.resurrection.intake.domain;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Un giorno e' una FINESTRA di istanti nel fuso dell'utente, non un dato salvato: [inizio del giorno, inizio del giorno dopo). Con
 * {@code atStartOfDay(zone)} i giorni di 23 o 25 ore (cambio d'ora) sono giusti. Le query selezionano e raggruppano con queste finestre.
 */
public final class Days {

    private Days() {
    }

    /** L'inizio del giorno (incluso). */
    public static Instant start(LocalDate day, ZoneId zone) {
        return day.atStartOfDay(zone).toInstant();
    }

    /** L'inizio del giorno dopo l'ultimo giorno {@code to} (escluso): il termine della finestra {@code [from, to]}. */
    public static Instant end(LocalDate to, ZoneId zone) {
        return to.plusDays(1).atStartOfDay(zone).toInstant();
    }
}
