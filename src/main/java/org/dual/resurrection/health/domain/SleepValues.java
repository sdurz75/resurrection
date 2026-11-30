package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.time.Instant;

/** Il sonno di una notte (assegnato al giorno del risveglio): ore totali e per fase, inizio e fine. Ogni valore puo' mancare. */
public record SleepValues(BigDecimal totalH, BigDecimal deepH, BigDecimal remH, BigDecimal coreH, BigDecimal awakeH, Instant start, Instant end) {
}
