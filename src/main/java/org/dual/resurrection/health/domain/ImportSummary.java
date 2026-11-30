package org.dual.resurrection.health.domain;

import java.time.LocalDate;
import java.util.List;

/** L'esito di un import: quanti giorni e allenamenti, il periodo coperto (o {@code null}) e le metriche saltate. */
public record ImportSummary(int days, int workouts, LocalDate from, LocalDate to, List<String> skippedMetrics) {
}
