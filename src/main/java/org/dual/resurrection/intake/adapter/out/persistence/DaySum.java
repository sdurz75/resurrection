package org.dual.resurrection.intake.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.LocalDate;

/** Riga dell'aggregato per giorno (costruttore JPQL). */
public record DaySum(LocalDate date, BigDecimal kcal, BigDecimal protein, BigDecimal carbs, BigDecimal fat, BigDecimal satFat, BigDecimal fiber, Long entries) {
}
