package org.dual.resurrection.meal.domain;

import java.util.List;
import org.dual.resurrection.food.domain.Nutrients;

/** Un pasto con le sue voci e il totale dei nutrienti. */
public record MealDetail(Meal meal, List<MealLine> lines, Nutrients total) {
}
