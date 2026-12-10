package org.dual.resurrection.health.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

/**
 * Quanto il peso segue le calorie mangiate, su un periodo. Tre letture, ciascuna con le sue soglie (sotto, non si risponde: mai un numero su dati che non
 * lo reggono):
 * <ol>
 *   <li><b>tendenza del peso</b> ({@link WeightTrend}: filtro di Hampel e Theil–Sen), in kg a settimana con la sua incertezza;</li>
 *   <li><b>bilancio</b>: la tendenza dice quanta energia e' entrata o uscita davvero ({@code pendenza · ρ}, con {@code ρ} = kcal per kg); il diario meno il
 *   consumo GREZZO dell'orologio dice quanta ne risulta dai registri. La differenza e' l'errore combinato di diario e orologio, quello che
 *   {@code WatchCalibration} trasforma in un fattore;</li>
 *   <li><b>correlazione settimanale</b>: per blocchi di 7 giorni che finiscono con il periodo, la mediana del peso (filtrato) di ogni settimana e la media
 *   dell'apporto dei suoi giorni registrati. Una coppia e' la variazione della mediana fra due settimane CONSECUTIVE contro l'apporto medio di quelle
 *   due settimane (la variazione fra due mediane abbraccia la seconda meta' della prima e la prima della seconda). Correlazione di Spearman (sui ranghi:
 *   un valore estremo non la sposta) e pendenza di Theil–Sen in kg a settimana per +100 kcal al giorno; a energia sola la pendenza attesa e'
 *   {@code 7 · 100 / ρ ≈ 0,09}.</li>
 * </ol>
 * Non c'e' mai un legame di causa: acqua, glicogeno, ciclo, un diario incompleto e il caso spostano il peso di settimana in settimana quanto una settimana
 * di calorie in piu'. Il giorno in corso non entra (lo esclude chi prepara i dati).
 */
public final class WeightEnergyLink {

    /** Pesate buone minime per parlare di tendenza. */
    public static final int MIN_WEIGH_INS = 6;
    /** Giorni minimi fra la prima e l'ultima pesata buona. */
    public static final int MIN_SPAN_DAYS = 14;
    /** Giorni registrati minimi per una media dell'apporto. */
    public static final int MIN_LOGGED_DAYS = 7;
    /** Giorni registrati minimi di una settimana perche' conti nella correlazione. */
    public static final int MIN_WEEK_LOGGED_DAYS = 4;
    /** Pesate buone minime di una settimana perche' conti nella correlazione. */
    public static final int MIN_WEEK_WEIGH_INS = 2;
    /** Coppie di settimane minime per una correlazione. */
    public static final int MIN_PAIRS = 6;
    /** Sotto questa differenza di apporto (kcal al giorno) due coppie non entrano nella pendenza (dividere per quasi zero). */
    static final double MIN_INTAKE_STEP = 25;

    /** Un giorno gia' ripulito: {@code eaten} = kcal del diario ({@code null} = non registrato o segnato incompleto), {@code burned} = consumo grezzo. */
    public record Day(LocalDate date, Double eaten, Double weightKg, Double burned) {
    }

    /** Perche' una lettura manca. */
    public enum Gap {
        /** Il periodo non contiene nessun giorno concluso. */
        NO_COMPLETE_DAYS,
        FEW_WEIGH_INS,
        SHORT_WEIGHT_SPAN,
        FEW_LOGGED_DAYS,
        /** Poche settimane con apporto e peso insieme. */
        FEW_WEEKS
    }

    /** La tendenza del peso: kg a settimana, errore standard (kg a settimana), pesate usate e scartate, giorni fra la prima e l'ultima. */
    public record Trend(double kgPerWeek, double standardError, int weighIns, int rejected, long spanDays) {
    }

    /** Apporto da diario e consumo grezzo sui giorni che hanno entrambi, e la tendenza del peso tradotta in energia (stessa unita': kcal al giorno). */
    public record Balance(double impliedByWeight, double impliedUncertainty, double recorded, int days, double meanBurn) {

        /** Quanto il bilancio dei registri sta sopra (positivo) quello che dice il peso. */
        public double gap() {
            return recorded - impliedByWeight;
        }
    }

    /** La correlazione settimanale: {@code pairs} coppie di settimane, Spearman, e kg a settimana per +100 kcal al giorno ({@code null} senza coppie utili). */
    public record Correlation(int weeks, int pairs, double spearman, Double kgPerWeekPer100Kcal) {
    }

    /**
     * L'esito. Ogni lettura e' presente o ha il suo motivo ({@code trendGap}, {@code correlationGap}); {@code balance} manca anche senza giorni con
     * apporto e consumo insieme.
     */
    public record Result(LocalDate from, LocalDate to, int loggedDays, Double meanIntake, Trend trend, Gap trendGap, Balance balance, Correlation correlation,
                         Gap correlationGap, double kcalPerKg) {
    }

    private WeightEnergyLink() {
    }

    /** {@code days} sono i giorni conclusi di [{@code from}, {@code to}] (qualunque ordine, anche con buchi). */
    public static Result analyze(LocalDate from, LocalDate to, List<Day> days, CalibrationParams params) {
        List<Day> sorted = days.stream().sorted(Comparator.comparing(Day::date)).toList();
        if (sorted.isEmpty()) {
            return new Result(from, to, 0, null, null, Gap.NO_COMPLETE_DAYS, null, null, Gap.NO_COMPLETE_DAYS, params.kcalPerKg());
        }
        List<Day> logged = sorted.stream().filter(d -> d.eaten() != null).toList();
        Double meanIntake = logged.size() >= MIN_LOGGED_DAYS ? logged.stream().mapToDouble(Day::eaten).average().orElse(Double.NaN) : null;

        List<WeightTrend.Sample> samples = sorted.stream().filter(d -> d.weightKg() != null).map(d -> new WeightTrend.Sample(d.date(), d.weightKg())).toList();
        List<WeightTrend.Sample> kept = WeightTrend.hampel(samples, params.weightMinDeviation());
        Optional<WeightTrend.Fit> fit = kept.size() < MIN_WEIGH_INS ? Optional.empty()
                : WeightTrend.fit(samples, params.weightMinDeviation(), params.minPairDays());
        Gap trendGap = null;
        Trend trend = null;
        if (kept.size() < MIN_WEIGH_INS || fit.isEmpty()) {
            trendGap = Gap.FEW_WEIGH_INS;
        } else if (fit.get().spanDays() < MIN_SPAN_DAYS) {
            trendGap = Gap.SHORT_WEIGHT_SPAN;
        } else {
            WeightTrend.Fit f = fit.get();
            trend = new Trend(f.slopePerDay() * 7, f.standardError() * 7, f.used(), f.rejected(), f.spanDays());
        }

        Balance balance = trend == null || meanIntake == null ? null : balance(sorted, trend, params);
        Correlation correlation = null;
        Gap correlationGap = null;
        if (logged.size() < MIN_LOGGED_DAYS) {
            correlationGap = Gap.FEW_LOGGED_DAYS;
        } else if (kept.size() < MIN_WEIGH_INS) {
            correlationGap = Gap.FEW_WEIGH_INS;
        } else {
            correlation = correlation(to, sorted, kept);
            if (correlation == null) {
                correlationGap = Gap.FEW_WEEKS;
            }
        }
        return new Result(from, to, logged.size(), meanIntake, trend, trendGap, balance, correlation, correlationGap, params.kcalPerKg());
    }

    /** Il bilancio sui giorni con apporto E consumo: stesso insieme per le due medie, come nella calibrazione. */
    private static Balance balance(List<Day> days, Trend trend, CalibrationParams params) {
        List<Day> paired = days.stream().filter(d -> d.eaten() != null && d.burned() != null).toList();
        if (paired.size() < MIN_LOGGED_DAYS) {
            return null;
        }
        double eaten = paired.stream().mapToDouble(Day::eaten).average().orElse(0);
        double burned = paired.stream().mapToDouble(Day::burned).average().orElse(0);
        double perDay = params.kcalPerKg() / 7;
        return new Balance(trend.kgPerWeek() * perDay, 1.96 * trend.standardError() * perDay, eaten - burned, paired.size(), burned);
    }

    private record Week(double meanIntake, double medianWeight) {
    }

    /** {@code null} con meno di {@link #MIN_PAIRS} coppie di settimane consecutive. */
    private static Correlation correlation(LocalDate to, List<Day> days, List<WeightTrend.Sample> kept) {
        LocalDate first = days.get(0).date();
        int blocks = (int) (ChronoUnit.DAYS.between(first, to) + 1) / 7;
        // la settimana 0 e' la piu' vecchia: i blocchi finiscono con {@code to}
        Week[] weeks = new Week[blocks];
        int usable = 0;
        for (int w = 0; w < blocks; w++) {
            LocalDate end = to.minusDays(7L * (blocks - 1 - w));
            LocalDate start = end.minusDays(6);
            List<Double> eaten = days.stream().filter(d -> !d.date().isBefore(start) && !d.date().isAfter(end) && d.eaten() != null).map(Day::eaten).toList();
            double[] weights = kept.stream().filter(s -> !s.date().isBefore(start) && !s.date().isAfter(end)).mapToDouble(WeightTrend.Sample::value).toArray();
            if (eaten.size() >= MIN_WEEK_LOGGED_DAYS && weights.length >= MIN_WEEK_WEIGH_INS) {
                weeks[w] = new Week(eaten.stream().mapToDouble(Double::doubleValue).average().orElse(0), WeightTrend.median(weights));
                usable++;
            }
        }
        List<double[]> pairs = new ArrayList<>();
        for (int w = 1; w < blocks; w++) {
            if (weeks[w] != null && weeks[w - 1] != null) {
                pairs.add(new double[] {(weeks[w - 1].meanIntake() + weeks[w].meanIntake()) / 2, weeks[w].medianWeight() - weeks[w - 1].medianWeight()});
            }
        }
        if (pairs.size() < MIN_PAIRS) {
            return null;
        }
        double[] x = pairs.stream().mapToDouble(p -> p[0]).toArray();
        double[] y = pairs.stream().mapToDouble(p -> p[1]).toArray();
        double rho = spearman(x, y);
        if (Double.isNaN(rho)) {
            // apporto o peso identici in tutte le settimane: nessuna correlazione da misurare
            return null;
        }
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < x.length; i++) {
            for (int j = i + 1; j < x.length; j++) {
                if (Math.abs(x[j] - x[i]) >= MIN_INTAKE_STEP) {
                    slopes.add((y[j] - y[i]) / (x[j] - x[i]));
                }
            }
        }
        Double perHundred = slopes.isEmpty() ? null : WeightTrend.median(slopes.stream().mapToDouble(Double::doubleValue).toArray()) * 100;
        return new Correlation(usable, pairs.size(), rho, perHundred);
    }

    /** Correlazione di Spearman: Pearson sui ranghi, con la media dei ranghi per i valori uguali; {@code NaN} se una serie e' costante. */
    static double spearman(double[] x, double[] y) {
        double[] rx = ranks(x);
        double[] ry = ranks(y);
        double mx = mean(rx);
        double my = mean(ry);
        double sxy = 0;
        double sxx = 0;
        double syy = 0;
        for (int i = 0; i < rx.length; i++) {
            sxy += (rx[i] - mx) * (ry[i] - my);
            sxx += (rx[i] - mx) * (rx[i] - mx);
            syy += (ry[i] - my) * (ry[i] - my);
        }
        return sxx == 0 || syy == 0 ? Double.NaN : sxy / Math.sqrt(sxx * syy);
    }

    private static double[] ranks(double[] values) {
        Integer[] order = new Integer[values.length];
        for (int i = 0; i < order.length; i++) {
            order[i] = i;
        }
        Arrays.sort(order, Comparator.comparingDouble(i -> values[i]));
        double[] ranks = new double[values.length];
        int i = 0;
        while (i < order.length) {
            int j = i;
            while (j + 1 < order.length && values[order[j + 1]] == values[order[i]]) {
                j++;
            }
            double rank = (i + j) / 2.0 + 1;
            for (int k = i; k <= j; k++) {
                ranks[order[k]] = rank;
            }
            i = j + 1;
        }
        return ranks;
    }

    private static double mean(double[] values) {
        return Arrays.stream(values).average().orElse(0);
    }
}
