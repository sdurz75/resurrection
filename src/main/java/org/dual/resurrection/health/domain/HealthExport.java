package org.dual.resurrection.health.domain;

import java.util.List;

/** Il contenuto utile di un export: giorni, allenamenti e le metriche saltate perche' in un'unita' sconosciuta (da dire nel riepilogo). */
public record HealthExport(List<DayValues> days, List<WorkoutValues> workouts, List<String> skippedMetrics) {
}
