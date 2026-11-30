package org.dual.resurrection.assistant.domain;

import java.math.BigDecimal;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * Cio' che il modello di visione ha letto su un'etichetta: il nome del prodotto (o {@code null}), l'unita', i valori come stampati e, se l'etichetta li da'
 * solo per porzione, la porzione in g/ml. {@link #per100()} riporta tutto a 100: la conversione la fa il codice.
 */
public record LabelReading(String productName, FoodUnit unit, Nutrients values, BigDecimal servingAmount) {

    /** I valori per 100 g/ml: quelli letti, oppure quelli della porzione riportati a 100. */
    public Nutrients per100() {
        return servingAmount == null ? values : values.per100From(servingAmount);
    }
}
