package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.dual.resurrection.intake.domain.DayTotals;

/**
 * Il bilancio calorico di un periodo: calorie ASSUNTE (il diario) meno CONSUMATE (Apple Health, attiva + a riposo). Solo dove e' onesto:
 * <ul>
 *   <li>consumate: solo i giorni con ENTRAMBE le energie (mai un consumo parziale preso per intero) e che CONTANO ({@code DayQuality});</li>
 *   <li>bilancio: solo i giorni con registrazioni nel diario E consumate; un giorno senza uno dei due e' «non disponibile», mai un deficit;</li>
 *   <li>oggi e' escluso dalle medie e dal bilancio (e' ancora in corso), come nelle medie del diario.</li>
 * </ul>
 * Positivo = surplus, negativo = deficit: un numero, non un giudizio.
 */
public record EnergyBalance(Map<LocalDate, BigDecimal> expenditure, Map<LocalDate, BigDecimal> balance, BigDecimal averageExpenditure, int expenditureDays,
                            BigDecimal averageBalance, int balanceDays, int excludedDays) {

    /**
     * {@code typical} sono i valori tipici della persona ({@code IHealth#typical}): i giorni che non contano
     * ({@code DayQuality}: orologio poco indossato, o esclusi dalla persona) restano fuori da consumate e bilancio, e {@code excludedDays} li conta.
     */
    public static EnergyBalance of(List<DayTotals> intakeDays, List<HealthDay> healthDays, LocalDate today, DayQuality.Typical typical) {
        return of(intakeDays, healthDays, today, typical, ExpenditureCorrection.RAW);
    }

    /**
     * Come {@link #of(List, List, LocalDate, DayQuality.Typical)}, con il consumo di ogni giorno moltiplicato per il fattore di {@code correction}
     * ({@code WatchCalibration}); {@link ExpenditureCorrection#RAW} lascia il consumo dell'orologio. Quali giorni contano non cambia.
     */
    public static EnergyBalance of(List<DayTotals> intakeDays, List<HealthDay> healthDays, LocalDate today, DayQuality.Typical typical,
                                   ExpenditureCorrection correction) {
        Map<LocalDate, BigDecimal> expenditure = new HashMap<>();
        int excluded = 0;
        for (HealthDay day : healthDays) {
            if (DayQuality.counts(day, typical)) {
                expenditure.put(day.getLocalDate(), correction.apply(day.getLocalDate(), day.expenditureKcal()));
            } else if (day.expenditureKcal() != null || Boolean.TRUE.equals(day.getExcluded())) {
                excluded++;
            }
        }
        Map<LocalDate, BigDecimal> balance = new HashMap<>();
        for (DayTotals day : intakeDays) {
            BigDecimal burned = expenditure.get(day.date());
            if (day.entries() > 0 && burned != null && !day.date().equals(today)) {
                balance.put(day.date(), day.total().kcal().subtract(burned));
            }
        }
        BigDecimal expenditureSum = BigDecimal.ZERO;
        int expenditureDays = 0;
        for (Map.Entry<LocalDate, BigDecimal> e : expenditure.entrySet()) {
            if (!e.getKey().equals(today)) {
                expenditureSum = expenditureSum.add(e.getValue());
                expenditureDays++;
            }
        }
        BigDecimal balanceSum = balance.values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return new EnergyBalance(Map.copyOf(expenditure), Map.copyOf(balance), average(expenditureSum, expenditureDays), expenditureDays,
                average(balanceSum, balance.size()), balance.size(), excluded);
    }

    /** Ci sono dati di Salute nel periodo (anche solo giorni esclusi: le tessere dicono quanti). */
    public boolean hasData() {
        return !expenditure.isEmpty() || excludedDays > 0;
    }

    private static BigDecimal average(BigDecimal sum, int days) {
        return days == 0 ? null : sum.divide(BigDecimal.valueOf(days), 2, RoundingMode.HALF_UP);
    }
}
