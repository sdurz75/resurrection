package org.dual.resurrection.intake.domain;

import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * L'analisi di un periodo [{@code from}, {@code to}] (giorni locali, estremi compresi).
 * <ul>
 *   <li>{@code days}: UN elemento per ogni giorno del periodo, anche quelli senza registrazioni ({@code entries == 0}: «non registrato», non «0 kcal»);</li>
 *   <li>{@code average}: media per giorno REGISTRATO, senza oggi se oggi e' nel periodo (e' ancora in corso); {@code averageDays} quanti giorni la formano
 *       ({@code average} nullo se nessuno); {@code todayPartial} dice se oggi e' nel periodo;</li>
 *   <li>{@code split}: ripartizione stimata dell'energia sul totale del periodo; {@code topFoods}: i cibi con piu' kcal.</li>
 * </ul>
 */
public record WindowAnalysis(LocalDate from, LocalDate to, List<DayTotals> days, int daysLogged, Nutrients total, Nutrients average, int averageDays,
                             boolean todayPartial, EnergySplit split, List<FoodShare> topFoods) {
}
