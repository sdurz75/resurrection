package org.dual.resurrection.assistant.domain;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;

/** I dati di una voce da proporre: valori PER 100 g/ml; {@code quantity} (o {@code null}) da registrare; {@code foodId} (o {@code null}) se e' gia' in anagrafica. */
public record ProposalLine(String name, Long foodId, FoodUnit unit, BigDecimal quantity, Nutrients per100, FoodSource source, String sourceUrl) {
}
