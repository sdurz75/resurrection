package org.dual.resurrection.intake.adapter.out.persistence;

import java.math.BigDecimal;

/** Riga dell'aggregato per cibo (costruttore JPQL). */
public record FoodSum(String name, BigDecimal kcal, Long times) {
}
