package org.dual.resurrection.intake.domain;

import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;

/**
 * Le parti del giorno in cui si raggruppano i consumi: {@code morning}, {@code lunch}, {@code afternoon}, {@code evening}, in quest'ordine. Le chiavi sono
 * fisse (etichette, tool della chat e prompt le nominano); si configurano solo gli orari. Per ogni parte:
 * <ul>
 *   <li>{@code from}: dove inizia. Pranzo, pomeriggio e sera iniziano dove dice la configurazione; la mattina arriva fino al pranzo e comprende anche la
 *   notte (prima dell'inizio della mattina non c'e' una parte a se'), quindi il suo {@code from} e' solo l'ora a cui si registra una mattina scelta a mano in
 *   un giorno PASSATO;</li>
 *   <li>{@code at}: l'ora a cui si registra la parte scelta a mano OGGI (anche non ancora arrivata); sta dentro la fascia.</li>
 * </ul>
 * Un valore incoerente e' un errore di configurazione e fa fallire l'avvio.
 */
public record DayParts(List<Part> parts) {

    public static final String MORNING = "morning";
    public static final String LUNCH = "lunch";
    public static final String AFTERNOON = "afternoon";
    public static final String EVENING = "evening";
    /** Le chiavi, in ordine: suffissi delle chiavi {@code today.part.*}. */
    public static final List<String> KEYS = List.of(MORNING, LUNCH, AFTERNOON, EVENING);

    /** Una parte del giorno con i suoi due orari. */
    public record Part(String key, LocalTime from, LocalTime at) {
    }

    public DayParts {
        if (parts == null || parts.size() != KEYS.size()) {
            throw new IllegalArgumentException("day parts: expected " + KEYS);
        }
        parts = List.copyOf(parts);
        for (int i = 0; i < KEYS.size(); i++) {
            Part part = parts.get(i);
            if (!KEYS.get(i).equals(part.key()) || part.from() == null || part.at() == null) {
                throw new IllegalArgumentException("day parts: '" + KEYS.get(i) + "' needs both 'from' and 'at'");
            }
        }
        for (int i = 1; i < parts.size(); i++) {
            if (!parts.get(i).from().isAfter(parts.get(i - 1).from())) {
                throw new IllegalArgumentException("day parts: '" + parts.get(i).key() + ".from' must be after '" + parts.get(i - 1).key() + ".from'");
            }
        }
        for (int i = 0; i < parts.size(); i++) {
            // la mattina comprende le ore prima del suo from; la sera arriva a mezzanotte
            LocalTime start = i == 0 ? LocalTime.MIN : parts.get(i).from();
            LocalTime end = i + 1 < parts.size() ? parts.get(i + 1).from() : null;
            LocalTime at = parts.get(i).at();
            if (at.isBefore(start) || (end != null && !at.isBefore(end))) {
                throw new IllegalArgumentException("day parts: '" + parts.get(i).key() + ".at' (" + at + ") is outside its band");
            }
        }
    }

    /** Gli orari di sempre: mattina fino alle 11 (si registra alle 8; in un giorno passato dalle 6), pranzo 11-15 (13), pomeriggio 15-19 (17), sera dalle 19 (20). */
    public static DayParts standard() {
        return new DayParts(List.of(new Part(MORNING, LocalTime.of(6, 0), LocalTime.of(8, 0)), new Part(LUNCH, LocalTime.of(11, 0), LocalTime.of(13, 0)),
                new Part(AFTERNOON, LocalTime.of(15, 0), LocalTime.of(17, 0)), new Part(EVENING, LocalTime.of(19, 0), LocalTime.of(20, 0))));
    }

    /** La parte a cui appartiene un orario locale. */
    public String partOf(LocalTime time) {
        String key = MORNING;
        for (int i = 1; i < parts.size(); i++) {
            if (!time.isBefore(parts.get(i).from())) {
                key = parts.get(i).key();
            }
        }
        return key;
    }

    /** La parte a cui appartiene un istante, nel fuso dato. */
    public String partOf(Instant instant, ZoneId zone) {
        return partOf(instant.atZone(zone).toLocalTime());
    }

    /** L'ora a cui si registra la parte {@code key} scelta a mano oggi; vuoto se la chiave non e' una parte. */
    public Optional<LocalTime> at(String key) {
        return find(key).map(Part::at);
    }

    /** L'ora a cui si registra la parte {@code key} scelta a mano in un giorno passato (l'inizio della fascia); vuoto se la chiave non e' una parte. */
    public Optional<LocalTime> start(String key) {
        return find(key).map(Part::from);
    }

    private Optional<Part> find(String key) {
        return key == null ? Optional.empty() : parts.stream().filter(p -> p.key().equals(key)).findFirst();
    }
}
