package org.dual.resurrection.assistant.adapter.in.ai;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Optional;
import org.dual.resurrection.intake.domain.DayParts;

/**
 * Il momento di un pasto come lo dice il modello: un giorno ({@code today}, {@code yesterday} o {@code YYYY-MM-DD}) e un orario {@code HH:mm} oppure una parte del giorno
 * ({@code now}, {@code morning}, {@code lunch}, {@code afternoon}, {@code evening}, con le fasce configurate in {@code DayParts}), entrambi locali e facoltativi. La conversione in istante la fa il codice nel fuso del browser dell'utente ({@code IUserZone}): il modello non scrive mai un istante. Oggi senza orario = adesso;
 * un altro giorno senza orario = mezzogiorno; una parte del giorno vale anche se non e' ancora arrivata. Un orario preciso nel futuro e i giorni oltre {@link #MAX_DAYS_BACK} sono rifiutati.
 */
final class TurnMoment {

    static final int MAX_DAYS_BACK = 60;

    private TurnMoment() {
    }

    /** @return l'istante, o {@code null} per «adesso» */
    static Instant resolve(String day, String time, LocalDate today, ZoneId zone, Instant now, DayParts parts) {
        LocalDate date = parseDay(day, today);
        if (date.isAfter(today) || date.isBefore(today.minusDays(MAX_DAYS_BACK))) {
            throw new IllegalArgumentException("The day must be between " + today.minusDays(MAX_DAYS_BACK) + " and today.");
        }
        if (time == null || time.isBlank() || "now".equalsIgnoreCase(time.strip())) {
            return date.equals(today) ? null : date.atTime(12, 0).atZone(zone).toInstant();
        }
        String word = time.strip().toLowerCase(java.util.Locale.ROOT);
        // una parte del giorno si registra all'ora configurata per lei (dentro la sua fascia)
        Optional<LocalTime> partTime = parts.at(word);
        if (partTime.isPresent()) {
            return date.atTime(partTime.get()).atZone(zone).toInstant();
        }
        LocalTime clock;
        try {
            clock = LocalTime.parse(time.strip().length() == 4 ? "0" + time.strip() : time.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("The time must be HH:mm.");
        }
        Instant at = date.atTime(clock).atZone(zone).toInstant();
        if (at.isAfter(now)) {
            throw new IllegalArgumentException("The time is in the future.");
        }
        return at;
    }

    /**
     * Un giorno per una LETTURA (daySummary, analyzePeriod): nessun limite all'indietro, perche' i {@link #MAX_DAYS_BACK} sono il tetto per
     * SCRIVERE nel diario, non per leggerlo; la lunghezza di un periodo la limita il servizio di analisi ({@code IIntakeAnalysis#MAX_DAYS}).
     * Solo il futuro e' rifiutato.
     */
    static LocalDate readDay(String day, LocalDate today) {
        LocalDate date = parseDay(day, today);
        if (date.isAfter(today)) {
            throw new IllegalArgumentException("The day cannot be after today (" + today + ").");
        }
        return date;
    }

    private static LocalDate parseDay(String day, LocalDate today) {
        if (day == null || day.isBlank() || "today".equalsIgnoreCase(day.strip())) {
            return today;
        }
        if ("yesterday".equalsIgnoreCase(day.strip())) {
            return today.minusDays(1);
        }
        try {
            return LocalDate.parse(day.strip());
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("The day must be 'today', 'yesterday' or YYYY-MM-DD.");
        }
    }
}
