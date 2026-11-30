package org.dual.resurrection.assistant.domain;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;

/** Un componente di un piatto fotografato, come stimato dal modello: nome, quantita' stimata e valori tipici per 100 g/ml. */
public record PlateComponent(String name, FoodUnit unit, BigDecimal quantity, Nutrients per100) {
}
