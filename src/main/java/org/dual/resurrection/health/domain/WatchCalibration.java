package org.dual.resurrection.health.domain;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.TreeMap;

/**
 * La calibrazione del consumo dell'orologio con la bilancia. Su un periodo abbastanza lungo l'energia si conserva:
 * <pre>
 *   apporto medio − k · consumo medio dell'orologio  =  ρ · pendenza del peso (kg/giorno)
 *   k̂ = (Ī − ρ·s) / Ē
 * </pre>
 * con {@code ρ} = {@link CalibrationParams#kcalPerKg} (7700 kcal/kg) e {@code k} il fattore che moltiplica il consumo dell'orologio (attivo + a riposo):
 * 0,88 vuol dire che l'orologio sovrastima del 12%. Il fattore e' MOBILE: per ogni giorno {@code d} si stima sulla finestra di
 * {@link CalibrationParams#windowDays} giorni che finisce in {@code d}.
 *
 * <h2>Quali giorni entrano</h2>
 * Ogni giorno si classifica una volta sola ({@link DayUse}), contro un riferimento centrato su quel giorno (la finestra di {@code windowDays} giorni
 * attorno a lui, non gli ultimi 60 giorni rispetto a oggi, che classificherebbero male i giorni vecchi):
 * <ul>
 *   <li>consumo: deve contare per {@link DayQuality} (orologio indossato, entrambe le energie) con i valori tipici del riferimento; un consumo oltre
 *   {@code mediana + 4 · 1,4826 · MAD} del riferimento e' un'anomalia ({@code DayQuality} scarta solo i giorni bassi); la scelta esplicita della persona
 *   (inclusa/esclusa) vince;</li>
 *   <li>diario: deve esserci almeno una registrazione, la persona non deve averlo segnato incompleto e l'apporto non deve stare sotto la meta' della
 *   mediana dei giorni registrati del riferimento (una giornata con un solo spuntino non e' una giornata di digiuno);</li>
 *   <li>oggi non entra mai (e' in corso).</li>
 * </ul>
 * {@code Ī} ed {@code Ē} sono medie sullo STESSO insieme di giorni (quelli validi per entrambe le cose): mescolare insiemi diversi distorcerebbe
 * {@code k}. La pendenza {@code s} invece e' sul tempo di calendario, con tutte le pesate della finestra, robusta ({@link WeightTrend}: filtro di Hampel e
 * Theil–Sen sulle coppie distanti almeno 7 giorni), cosi' scalini di acqua e glicogeno e pesate sbagliate non spostano la stima.
 *
 * <h2>Quando non c'e' una stima</h2>
 * Senza abbastanza dati non si inventa nulla (mai un falso «1,00 corretto»): servono pesate buone che coprano almeno {@code minWeightSpanDays} giorni,
 * almeno {@code minWeighIns} pesate e almeno {@code minPairedDays} giorni validi che siano anche {@code minPairedShare} della finestra ({@link Gap}).
 *
 * <h2>Incertezza e restringimento</h2>
 * L'errore della stima viene quasi tutto dalla pendenza del peso: {@code σk = ρ · SE(s) / Ē}. La stima si restringe verso 1 (un orologio corretto) quanto
 * piu' e' incerta, come una media bayesiana con un a priori normale di deviazione {@code priorSd} (0,15): {@code k = 1 + (k̂ − 1) · w} con
 * {@code w = τ² / (τ² + σk²)}; la banda al 95% e' {@code k ± 1,96 · σk · √w}. Un {@code k} fuori da [{@code minFactor}; {@code maxFactor}] dopo il
 * restringimento non e' plausibile (diario molto incompleto, bilancia cambiata...) e la finestra resta senza stima ({@link Gap#IMPLAUSIBLE}).
 *
 * <h2>Giro vita</h2>
 * Il giro vita non entra nella formula (nessuna conversione affidabile da centimetri a calorie, misura rumorosa e rara), ma distingue il grasso
 * dall'acqua: se il peso cambia di piu' di {@code waistWeightKgWeek} a settimana e il giro vita (almeno {@code minWaistSamples} misure su
 * {@code minWaistSpanDays} giorni) va nel verso opposto di piu' di {@code waistCmWeek}, la variazione di peso e' probabilmente acqua o glicogeno:
 * {@code σk} raddoppia (stima piu' vicina a 1, banda piu' larga) e la stima lo dice ({@link Estimate#waistDisagrees}). Senza misure non cambia nulla.
 *
 * <h2>Limiti</h2>
 * Il fattore assorbe ogni errore sistematico del bilancio, non solo quello dell'orologio: un diario che dimentica sempre il 10% delle calorie
 * abbassa {@code k} come un orologio che sovrastima. E' l'errore combinato «orologio + diario». Per costruzione, sui giorni validi della sua finestra il
 * bilancio corretto (prima del restringimento) e' esattamente {@code ρ · s}: che coincida col peso non e' una conferma. Si importa solo l'ultima pesata
 * del giorno (rumore fra mattina e sera) e {@code ρ} e' una media (dipende da quanto della perdita e' grasso).
 */
public final class WatchCalibration {

    private static final double MAD_SCALE = 1.4826;

    /** Come la calibrazione usa un giorno. */
    public enum DayUse {
        /** Entra nella stima: apporto e consumo validi. */
        USED,
        /** Oggi, ancora in corso. */
        TODAY,
        /** Nessun consumo dall'orologio (o una sola delle due energie). */
        NO_ENERGY,
        /** Orologio poco indossato ({@code DayQuality}: giornata parziale). */
        WATCH_PARTIAL,
        /** Esclusa dalla persona nella pagina Salute. */
        WATCH_EXCLUDED,
        /** Consumo anomalo, molto sopra quello tipico. */
        ENERGY_OUTLIER,
        /** Nessuna registrazione nel diario. */
        NO_INTAKE,
        /** Apporto molto sotto quello tipico: diario probabilmente incompleto. */
        INTAKE_LOW,
        /** Segnata incompleta dalla persona. */
        INTAKE_FLAGGED
    }

    /** Perche' una finestra non ha una stima. */
    public enum Gap {
        /** Meno di 3 pesate buone, o nessuna coppia abbastanza distante. */
        NO_WEIGHT_TREND,
        FEW_WEIGH_INS,
        SHORT_WEIGHT_SPAN,
        FEW_PAIRED_DAYS,
        /** Fattore fuori dall'intervallo plausibile. */
        IMPLAUSIBLE
    }

    /**
     * La stima di una finestra: {@code factor} (dopo il restringimento) con la banda al 95% [{@code low}; {@code high}], {@code rawFactor} = {@code k̂}
     * prima del restringimento, pendenza del peso e del giro vita (a settimana; giro vita {@code null} senza misure sufficienti), giorni validi, pesate
     * usate e scartate, apporto e consumo medi dei giorni validi.
     */
    public record Estimate(LocalDate end, LocalDate windowFrom, double factor, double low, double high, double rawFactor, double weightKgPerWeek,
                           Double waistCmPerWeek, boolean waistDisagrees, int pairedDays, int weighIns, int rejectedWeighIns, double meanIntake,
                           double meanWatch) {
    }

    /** Una finestra: la stima o il motivo per cui manca (uno dei due e' {@code null}). */
    public record Window(LocalDate end, Estimate estimate, Gap gap) {
    }

    /** L'esito: le finestre in ordine di data e come e' stato usato ogni giorno. Immutabile. */
    public static final class Calibration implements ExpenditureCorrection {

        public static final Calibration EMPTY = new Calibration(List.of(), Map.of());

        private final List<Window> windows;
        private final Map<LocalDate, DayUse> uses;
        private final TreeMap<LocalDate, Estimate> valid = new TreeMap<>();

        public Calibration(List<Window> windows, Map<LocalDate, DayUse> uses) {
            this.windows = List.copyOf(windows);
            this.uses = Map.copyOf(uses);
            this.windows.stream().filter(w -> w.estimate() != null).forEach(w -> valid.put(w.end(), w.estimate()));
        }

        public List<Window> windows() {
            return windows;
        }

        /** Come e' stato usato ogni giorno dei dati letti. */
        public Map<LocalDate, DayUse> uses() {
            return uses;
        }

        /**
         * Il fattore di un giorno: la stima piu' recente fra quelle che finiscono entro quel giorno (tenuta nei buchi); prima della prima stima, la prima
         * stima disponibile. {@code null} se non ce n'e' nessuna.
         */
        @Override
        public BigDecimal factorOn(LocalDate date) {
            if (valid.isEmpty()) {
                return null;
            }
            Map.Entry<LocalDate, Estimate> e = valid.floorEntry(date);
            return BigDecimal.valueOf((e == null ? valid.firstEntry() : e).getValue().factor()).setScale(4, RoundingMode.HALF_UP);
        }

        /** C'e' almeno una stima. */
        public boolean available() {
            return !valid.isEmpty();
        }

        /** L'ultima stima valida. */
        public Optional<Estimate> latestEstimate() {
            return valid.isEmpty() ? Optional.empty() : Optional.of(valid.lastEntry().getValue());
        }

        /** L'ultima finestra calcolata (con la stima o il motivo per cui manca). */
        public Optional<Window> latest() {
            return windows.isEmpty() ? Optional.empty() : Optional.of(windows.get(windows.size() - 1));
        }

        /** Il fattore medio applicato ai giorni dati ({@code null} senza stime o senza giorni). */
        public Double averageFactor(Collection<LocalDate> days) {
            if (valid.isEmpty() || days.isEmpty()) {
                return null;
            }
            return days.stream().mapToDouble(d -> factorOn(d).doubleValue()).average().orElse(1);
        }
    }

    private WatchCalibration() {
    }

    /**
     * Calibra le finestre che finiscono fra {@code firstEnd} e {@code lastEnd} (compresi). {@code days} sono i giorni disponibili (anche senza dati: un
     * giorno assente vale come vuoto), che dovrebbero coprire almeno {@code windowDays} giorni prima di {@code firstEnd}; {@code today} non entra mai.
     */
    public static Calibration calibrate(List<CalibrationDay> days, LocalDate today, LocalDate firstEnd, LocalDate lastEnd, CalibrationParams p) {
        Map<LocalDate, CalibrationDay> byDate = new HashMap<>();
        days.forEach(d -> byDate.put(d.date(), d));
        if (days.isEmpty() || lastEnd.isBefore(firstEnd)) {
            return Calibration.EMPTY;
        }
        LocalDate dataFrom = days.stream().map(CalibrationDay::date).min(LocalDate::compareTo).orElseThrow();
        LocalDate dataTo = days.stream().map(CalibrationDay::date).max(LocalDate::compareTo).orElseThrow();
        Map<LocalDate, DayUse> uses = new HashMap<>();
        for (LocalDate d = dataFrom; !d.isAfter(dataTo); d = d.plusDays(1)) {
            uses.put(d, classify(d, byDate, today, dataFrom, dataTo, p));
        }
        List<Window> windows = new ArrayList<>();
        for (LocalDate end = firstEnd; !end.isAfter(lastEnd); end = end.plusDays(1)) {
            windows.add(window(end, byDate, uses, p));
        }
        return new Calibration(windows, uses);
    }

    /** Come si usa un giorno, contro il riferimento centrato su di lui. */
    static DayUse classify(LocalDate date, Map<LocalDate, CalibrationDay> byDate, LocalDate today, LocalDate dataFrom, LocalDate dataTo, CalibrationParams p) {
        if (!date.isBefore(today)) {
            return DayUse.TODAY;
        }
        CalibrationDay day = byDate.get(date);
        HealthDay health = day == null ? null : day.health();
        if (health != null && Boolean.TRUE.equals(health.getExcluded())) {
            return DayUse.WATCH_EXCLUDED;
        }
        if (health == null || health.expenditureKcal() == null) {
            return DayUse.NO_ENERGY;
        }
        List<CalibrationDay> reference = reference(date, byDate, today, dataFrom, dataTo, p);
        List<HealthDay> referenceHealth = reference.stream().map(CalibrationDay::health).filter(h -> h != null).toList();
        DayQuality.Status status = DayQuality.status(health, DayQuality.typical(referenceHealth));
        if (status == DayQuality.Status.PARTIAL) {
            return DayUse.WATCH_PARTIAL;
        }
        if (status != DayQuality.Status.INCLUDED_BY_USER) {
            double[] burned = referenceHealth.stream().filter(h -> !Boolean.TRUE.equals(h.getExcluded()) && h.expenditureKcal() != null)
                    .mapToDouble(h -> h.expenditureKcal().doubleValue()).toArray();
            if (burned.length >= DayQuality.MIN_HISTORY) {
                double median = WeightTrend.median(burned);
                double limit = median + p.energyOutlierSigmas() * MAD_SCALE * WeightTrend.mad(burned, median);
                if (health.expenditureKcal().doubleValue() > limit) {
                    return DayUse.ENERGY_OUTLIER;
                }
            }
        }
        if (day.intakeKcal() == null) {
            return DayUse.NO_INTAKE;
        }
        if (day.intakeFlaggedIncomplete()) {
            return DayUse.INTAKE_FLAGGED;
        }
        double[] eaten = reference.stream().filter(r -> r.intakeKcal() != null).mapToDouble(r -> r.intakeKcal().doubleValue()).toArray();
        if (eaten.length >= DayQuality.MIN_HISTORY && day.intakeKcal().doubleValue() < p.minIntakeShare() * WeightTrend.median(eaten)) {
            return DayUse.INTAKE_LOW;
        }
        return DayUse.USED;
    }

    /** I giorni del riferimento di {@code date}: {@code windowDays} giorni centrati su di lui, dentro i dati e prima di oggi. */
    private static List<CalibrationDay> reference(LocalDate date, Map<LocalDate, CalibrationDay> byDate, LocalDate today, LocalDate dataFrom, LocalDate dataTo,
                                                  CalibrationParams p) {
        int half = p.windowDays() / 2;
        LocalDate from = date.minusDays(half).isBefore(dataFrom) ? dataFrom : date.minusDays(half);
        LocalDate to = date.plusDays(half);
        LocalDate last = today.minusDays(1).isBefore(dataTo) ? today.minusDays(1) : dataTo;
        if (to.isAfter(last)) {
            to = last;
        }
        List<CalibrationDay> reference = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(to); d = d.plusDays(1)) {
            CalibrationDay day = byDate.get(d);
            if (day != null) {
                reference.add(day);
            }
        }
        return reference;
    }

    private static Window window(LocalDate end, Map<LocalDate, CalibrationDay> byDate, Map<LocalDate, DayUse> uses, CalibrationParams p) {
        LocalDate from = end.minusDays(p.windowDays() - 1L);
        double intakeSum = 0;
        double watchSum = 0;
        int paired = 0;
        List<WeightTrend.Sample> weights = new ArrayList<>();
        List<WeightTrend.Sample> waists = new ArrayList<>();
        for (LocalDate d = from; !d.isAfter(end); d = d.plusDays(1)) {
            CalibrationDay day = byDate.get(d);
            if (day == null) {
                continue;
            }
            if (uses.get(d) == DayUse.USED) {
                intakeSum += day.intakeKcal().doubleValue();
                watchSum += day.health().expenditureKcal().doubleValue();
                paired++;
            }
            if (day.health() != null && day.health().getWeightKg() != null) {
                weights.add(new WeightTrend.Sample(d, day.health().getWeightKg().doubleValue()));
            }
            if (day.health() != null && day.health().getWaistCm() != null) {
                waists.add(new WeightTrend.Sample(d, day.health().getWaistCm().doubleValue()));
            }
        }
        Optional<WeightTrend.Fit> weight = WeightTrend.fit(weights, p.weightMinDeviation(), p.minPairDays());
        if (weight.isEmpty()) {
            return new Window(end, null, Gap.NO_WEIGHT_TREND);
        }
        WeightTrend.Fit fit = weight.get();
        if (fit.used() < p.minWeighIns()) {
            return new Window(end, null, Gap.FEW_WEIGH_INS);
        }
        if (fit.spanDays() < p.minWeightSpanDays()) {
            return new Window(end, null, Gap.SHORT_WEIGHT_SPAN);
        }
        if (paired < Math.max(p.minPairedDays(), (int) Math.ceil(p.minPairedShare() * p.windowDays()))) {
            return new Window(end, null, Gap.FEW_PAIRED_DAYS);
        }
        double meanIntake = intakeSum / paired;
        double meanWatch = watchSum / paired;
        double rawFactor = (meanIntake - p.kcalPerKg() * fit.slopePerDay()) / meanWatch;
        double sigma = p.kcalPerKg() * fit.standardError() / meanWatch;
        double weightWeek = fit.slopePerDay() * 7;
        Double waistWeek = null;
        boolean disagrees = false;
        if (waists.size() >= p.minWaistSamples()) {
            Optional<WeightTrend.Fit> waist = WeightTrend.fit(waists, p.waistMinDeviation(), p.minPairDays());
            if (waist.isPresent() && waist.get().spanDays() >= p.minWaistSpanDays()) {
                waistWeek = waist.get().slopePerDay() * 7;
                disagrees = Math.abs(weightWeek) > p.waistWeightKgWeek() && waistWeek * Math.signum(weightWeek) < -p.waistCmWeek();
            }
        }
        if (disagrees) {
            sigma *= 2;
        }
        double tau2 = p.priorSd() * p.priorSd();
        double w = Double.isFinite(sigma) ? tau2 / (tau2 + sigma * sigma) : 0;
        double factor = 1 + (rawFactor - 1) * w;
        if (!Double.isFinite(factor) || factor < p.minFactor() || factor > p.maxFactor()) {
            return new Window(end, null, Gap.IMPLAUSIBLE);
        }
        double half = Double.isFinite(sigma) ? 1.96 * sigma * Math.sqrt(w) : 1.96 * p.priorSd();
        return new Window(end, new Estimate(end, from, factor, factor - half, factor + half, rawFactor, weightWeek, waistWeek, disagrees, paired, fit.used(),
                fit.rejected(), meanIntake, meanWatch), null);
    }
}
