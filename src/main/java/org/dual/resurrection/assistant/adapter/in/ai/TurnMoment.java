package org.dual.resurrection.assistant.adapter.in.ai;

import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Map;

/**
 * Il momento di un pasto come lo dice il modello: un giorno ({@code today}, {@code yesterday} o {@code YYYY-MM-DD}) e un orario {@code HH:mm} oppure una parte del giorno
 * ({@code now}, {@code morning}, {@code lunch}, {@code afternoon}, {@code evening}), entrambi locali e facoltativi. La conversione in istante la fa il codice nel fuso dell'app: il modello non scrive mai un istante. Oggi senza orario = adesso;
 * un altro giorno senza orario = mezzogiorno; una parte del giorno vale anche se non e' ancora arrivata. Un orario preciso nel futuro e i giorni oltre {@link #MAX_DAYS_BACK} sono rifiutati.
 */
final class TurnMoment {

    static final int MAX_DAYS_BACK = 60;
    /** Le parti del giorno che si possono dire al posto di un orario, con l'ora a cui si registrano (dentro la fascia di ognuna). */
    private static final Map<String, Integer> PART_HOUR = Map.of("morning", 8, "lunch", 13, "afternoon", 17, "evening", 20);

    private TurnMoment() {
    }

    /** @return l'istante, o {@code null} per «adesso» */
    static Instant resolve(String day, String time, LocalDate today, ZoneId zone, Instant now) {
        LocalDate date = parseDay(day, today);
        if (date.isAfter(today) || date.isBefore(today.minusDays(MAX_DAYS_BACK))) {
            throw new IllegalArgumentException("The day must be between " + today.minusDays(MAX_DAYS_BACK) + " and today.");
        }
        if (time == null || time.isBlank() || "now".equalsIgnoreCase(time.strip())) {
            return date.equals(today) ? null : date.atTime(12, 0).atZone(zone).toInstant();
        }
        String word = time.strip().toLowerCase(java.util.Locale.ROOT);
        Integer partHour = PART_HOUR.get(word);
        if (partHour != null) {
            return date.atTime(partHour, 0).atZone(zone).toInstant();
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

    /** Solo il giorno, con gli stessi limiti di {@link #resolve}. */
    static LocalDate day(String day, LocalDate today) {
        LocalDate date = parseDay(day, today);
        if (date.isAfter(today) || date.isBefore(today.minusDays(MAX_DAYS_BACK))) {
            throw new IllegalArgumentException("The day must be between " + today.minusDays(MAX_DAYS_BACK) + " and today.");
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
