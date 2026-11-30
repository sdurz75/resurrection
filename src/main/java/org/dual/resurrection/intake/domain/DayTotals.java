package org.dual.resurrection.intake.domain;

import java.time.LocalDate;
import org.dual.resurrection.food.domain.Nutrients;

/** Il totale di un giorno: nutrienti e numero di consumi. */
public record DayTotals(LocalDate date, Nutrients total, int entries) {
}
