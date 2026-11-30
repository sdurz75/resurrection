package org.dual.resurrection.meal.domain;

import org.dual.resurrection.food.domain.Nutrients;

/** Una riga dell'elenco dei pasti: il pasto, quante voci ha e il totale. */
public record MealSummary(Meal meal, int items, Nutrients total) {
}
