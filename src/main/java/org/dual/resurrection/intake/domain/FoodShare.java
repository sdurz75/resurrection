package org.dual.resurrection.intake.domain;

import java.math.BigDecimal;

/** Un cibo fra i piu' «pesanti» di un periodo: nome (come registrato), kcal totali e quante volte e' stato registrato. */
public record FoodShare(String name, BigDecimal kcal, long times) {
}
