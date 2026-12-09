package org.dual.resurrection.health.domain;

import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * La tendenza robusta di una misura del corpo nel tempo (peso, giro vita): quanto cambia al giorno, al netto delle misure sbagliate e degli sbalzi brevi.
 * Due passi, entrambi indifferenti a pochi valori estremi:
 * <ol>
 *   <li><b>filtro di Hampel</b> ({@link #hampel}): ogni misura si confronta con la mediana delle {@link #NEIGHBOURS} vicine per parte (entro
 *   {@link #MAX_NEIGHBOUR_DAYS} giorni); si scarta se se ne allontana piu' di {@code 3 · 1,4826 · MAD} (la MAD scalata e' una deviazione standard
 *   robusta) e comunque piu' di una soglia assoluta (0,8 kg per il peso: sotto, e' il normale rumore di acqua e pasti). Toglie le misure singole
 *   sbagliate (bilancia su un tappeto, pesata vestiti);</li>
 *   <li><b>pendenza di Theil–Sen</b> ({@link #fit}): la mediana delle pendenze fra tutte le coppie di misure distanti almeno {@code minPairDays} giorni.
 *   Uno scalino di acqua o glicogeno di 1-3 giorni (pasto salato, ricarica di carboidrati, ciclo) entra solo in poche coppie e non sposta la mediana;
 *   gli estremi della finestra non contano piu' degli altri punti, a differenza di una differenza fra primo e ultimo valore o di una media mobile.</li>
 * </ol>
 * L'errore standard della pendenza viene dai residui ({@code 1,4826 · MAD / √Sxx}), gonfiato per l'autocorrelazione dei residui (le oscillazioni
 * d'acqua durano piu' giorni: i residui vicini non sono indipendenti), con il fattore AR(1) {@code √((1+r)/(1−r))}, {@code r} limitato a [0; 0,9].
 */
public final class WeightTrend {

    /** Vicine per parte nel filtro di Hampel. */
    public static final int NEIGHBOURS = 3;
    /** Oltre questa distanza una misura non e' piu' «vicina» (pesate rade). */
    public static final int MAX_NEIGHBOUR_DAYS = 10;
    /** Quante deviazioni robuste separano una misura buona da una da scartare. */
    public static final double HAMPEL_SIGMAS = 3.0;
    private static final double MAD_SCALE = 1.4826;
    private static final double MAX_AUTOCORRELATION = 0.9;

    /** Una misura in un giorno. */
    public record Sample(LocalDate date, double value) {
    }

    /**
     * La tendenza: {@code slopePerDay} (unita' al giorno), {@code standardError} della pendenza, misure usate e scartate dal filtro, primo e ultimo giorno
     * delle misure usate.
     */
    public record Fit(double slopePerDay, double standardError, int used, int rejected, LocalDate first, LocalDate last) {

        /** Giorni fra la prima e l'ultima misura usata. */
        public long spanDays() {
            return ChronoUnit.DAYS.between(first, last);
        }
    }

    private WeightTrend() {
    }

    /** Le misure che passano il filtro di Hampel (in ordine di data); {@code minDeviation} = soglia assoluta sotto la quale non si scarta mai. */
    public static List<Sample> hampel(List<Sample> samples, double minDeviation) {
        List<Sample> sorted = samples.stream().sorted((a, b) -> a.date().compareTo(b.date())).toList();
        List<Sample> kept = new ArrayList<>();
        for (int i = 0; i < sorted.size(); i++) {
            Sample s = sorted.get(i);
            List<Double> around = new ArrayList<>();
            for (int j = Math.max(0, i - NEIGHBOURS); j <= Math.min(sorted.size() - 1, i + NEIGHBOURS); j++) {
                if (Math.abs(ChronoUnit.DAYS.between(s.date(), sorted.get(j).date())) <= MAX_NEIGHBOUR_DAYS) {
                    around.add(sorted.get(j).value());
                }
            }
            if (around.size() < 3) {
                // troppo poche vicine per giudicare: si tiene (la mediana di Theil–Sen la regge comunque)
                kept.add(s);
                continue;
            }
            double[] values = around.stream().mapToDouble(Double::doubleValue).toArray();
            double median = median(values);
            double threshold = Math.max(HAMPEL_SIGMAS * MAD_SCALE * mad(values, median), minDeviation);
            if (Math.abs(s.value() - median) <= threshold) {
                kept.add(s);
            }
        }
        return kept;
    }

    /**
     * Filtro di Hampel e pendenza di Theil–Sen sulle coppie distanti almeno {@code minPairDays} giorni. Vuoto con meno di 3 misure buone o senza
     * nessuna coppia abbastanza distante.
     */
    public static Optional<Fit> fit(List<Sample> samples, double minDeviation, int minPairDays) {
        List<Sample> kept = hampel(samples, minDeviation);
        if (kept.size() < 3) {
            return Optional.empty();
        }
        LocalDate origin = kept.get(0).date();
        int n = kept.size();
        double[] t = new double[n];
        double[] y = new double[n];
        for (int i = 0; i < n; i++) {
            t[i] = ChronoUnit.DAYS.between(origin, kept.get(i).date());
            y[i] = kept.get(i).value();
        }
        List<Double> slopes = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            for (int j = i + 1; j < n; j++) {
                if (t[j] - t[i] >= minPairDays) {
                    slopes.add((y[j] - y[i]) / (t[j] - t[i]));
                }
            }
        }
        if (slopes.isEmpty()) {
            return Optional.empty();
        }
        double slope = median(slopes.stream().mapToDouble(Double::doubleValue).toArray());
        double[] offsets = new double[n];
        for (int i = 0; i < n; i++) {
            offsets[i] = y[i] - slope * t[i];
        }
        double intercept = median(offsets);
        double[] residuals = new double[n];
        for (int i = 0; i < n; i++) {
            residuals[i] = y[i] - (intercept + slope * t[i]);
        }
        double sigma = MAD_SCALE * mad(residuals, median(residuals));
        double meanT = Arrays.stream(t).average().orElse(0);
        double sxx = Arrays.stream(t).map(v -> (v - meanT) * (v - meanT)).sum();
        double se = sxx == 0 ? Double.POSITIVE_INFINITY : sigma / Math.sqrt(sxx) * autocorrelationInflation(residuals);
        return Optional.of(new Fit(slope, se, n, samples.size() - n, kept.get(0).date(), kept.get(n - 1).date()));
    }

    /** {@code √((1+r)/(1−r))} con {@code r} = autocorrelazione dei residui consecutivi, limitata a [0; 0,9]. */
    private static double autocorrelationInflation(double[] residuals) {
        if (residuals.length < 3) {
            return 1;
        }
        double mean = Arrays.stream(residuals).average().orElse(0);
        double num = 0;
        double den = 0;
        for (int i = 0; i < residuals.length; i++) {
            den += (residuals[i] - mean) * (residuals[i] - mean);
            if (i > 0) {
                num += (residuals[i] - mean) * (residuals[i - 1] - mean);
            }
        }
        double r = den == 0 ? 0 : Math.min(Math.max(num / den, 0), MAX_AUTOCORRELATION);
        return Math.sqrt((1 + r) / (1 - r));
    }

    static double median(double[] values) {
        double[] v = values.clone();
        Arrays.sort(v);
        int mid = v.length / 2;
        return v.length % 2 == 1 ? v[mid] : (v[mid - 1] + v[mid]) / 2;
    }

    static double mad(double[] values, double median) {
        double[] dev = new double[values.length];
        for (int i = 0; i < values.length; i++) {
            dev[i] = Math.abs(values[i] - median);
        }
        return median(dev);
    }
}
