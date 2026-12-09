package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Un giorno visto dalla calibrazione: l'apporto del diario ({@code intakeKcal} {@code null} = non registrato), se la persona l'ha segnato incompleto e il
 * giorno di salute ({@code null} = nessun dato dall'orologio).
 */
public record CalibrationDay(LocalDate date, BigDecimal intakeKcal, boolean intakeFlaggedIncomplete, HealthDay health) {
}
