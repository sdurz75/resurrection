package org.dual.resurrection.intake.application;

import java.time.LocalTime;
import java.util.List;
import org.dual.resurrection.intake.domain.DayParts;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.day-parts.*}: per ogni parte del giorno {@code from} e {@code at} ({@code HH:mm}); i valori di partenza sono in {@code application.yml}.
 * Le regole di coerenza sono quelle di {@code DayParts}.
 */
@ConfigurationProperties("app.day-parts")
record DayPartsProperties(Slot morning, Slot lunch, Slot afternoon, Slot evening) {

    record Slot(LocalTime from, LocalTime at) {
    }

    DayParts toDayParts() {
        return new DayParts(List.of(part(DayParts.MORNING, morning), part(DayParts.LUNCH, lunch), part(DayParts.AFTERNOON, afternoon), part(DayParts.EVENING, evening)));
    }

    private static DayParts.Part part(String key, Slot slot) {
        if (slot == null) {
            throw new IllegalArgumentException("day parts: app.day-parts." + key + " is missing");
        }
        return new DayParts.Part(key, slot.from(), slot.at());
    }
}
