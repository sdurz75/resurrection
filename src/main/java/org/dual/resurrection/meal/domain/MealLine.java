package org.dual.resurrection.meal.domain;

import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.Nutrients;

/** Una voce di un pasto con il suo cibo e i nutrienti per quella quantita'. */
public record MealLine(MealItem item, Food food, Nutrients nutrients) {
}
