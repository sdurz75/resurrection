package org.dual.resurrection.health.domain;

import java.math.BigDecimal;

/**
 * Giro vita e metriche cardio-respiratorie di un giorno, gia' aggregate (ultimo valore del giorno per giro vita e VO2 max, media dei campioni per le altre).
 * {@code null} = la metrica non c'era nel file: l'import non tocca il valore salvato.
 */
public record VitalValues(BigDecimal waistCm, BigDecimal restingHr, BigDecimal walkingHr, BigDecimal hrvMs, BigDecimal vo2Max, BigDecimal respRate) {
}
