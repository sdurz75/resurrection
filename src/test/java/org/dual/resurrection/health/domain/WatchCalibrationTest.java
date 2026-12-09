package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;

/**
 * La calibrazione su serie sintetiche con un errore dell'orologio noto: il fabbisogno vero e' 2400 kcal, l'orologio ne segna il 15% in piu', il peso
 * segue il bilancio vero (7700 kcal/kg) piu' il rumore della bilancia.
 */
class WatchCalibrationTest {

    private static final LocalDate START = LocalDate.of(2026, 6, 1);
    private static final double TRUE_BURN = 2400;
    private static final double WATCH_ERROR = 1.15;
    private static final double TRUE_FACTOR = 1 / WATCH_ERROR;
    private static final CalibrationParams P = CalibrationParams.DEFAULTS;
    /** Senza restringimento ne' limiti: la stima grezza. */
    private static final CalibrationParams NO_PRIOR = new CalibrationParams(42, 7700, 28, 12, 20, 0.5, 7, 0.8, 1.5, 0.5, 4.0, 1e6, 0.01, 100, 4, 21, 0.25, 0.5);

    /** Un giorno sintetico modificabile. */
    record Day(LocalDate date, Double intake, Double active, Double basal, Double weight, Double waist, Integer standHours, Boolean excluded, boolean flagged) {

        Day with(UnaryOperator<Day> change) {
            return change.apply(this);
        }

        CalibrationDay toCalibrationDay() {
            HealthDay h = null;
            if (active != null || basal != null || weight != null || waist != null) {
                h = new HealthDay("x", date);
                h.merge(new DayValues(date, bd(active), bd(basal), null, bd(weight), null, standHours,
                        waist == null ? null : new VitalValues(bd(waist), null, null, null, null, null)));
                h.setExclusion(excluded);
            }
            return new CalibrationDay(date, bd(intake), flagged, h);
        }

        private static BigDecimal bd(Double v) {
            return v == null ? null : BigDecimal.valueOf(v);
        }
    }

    /** {@code days} giorni con deficit vero medio di 500 kcal; rumore deterministico. */
    private static List<Day> series(int days, double scaleNoise) {
        Random r = new Random(42);
        List<Day> out = new ArrayList<>();
        double weight = 85;
        for (int i = 0; i < days; i++) {
            double intake = 1900 + 250 * r.nextGaussian();
            double trueBurn = TRUE_BURN + 150 * r.nextGaussian();
            double watchActive = (trueBurn - 1800) * WATCH_ERROR + 1800 * (WATCH_ERROR - 1);
            double watchBasal = 1800;
            // il watch sbaglia in proporzione: attivo + riposo = 1,15 * vero
            double scale = (trueBurn * WATCH_ERROR) / (watchActive + watchBasal);
            out.add(new Day(START.plusDays(i), intake, watchActive * scale, watchBasal * scale, weight + scaleNoise * r.nextGaussian(), null, null, null, false));
            weight += (intake - trueBurn) / 7700;
        }
        return out;
    }

    private static WatchCalibration.Calibration run(List<Day> days, CalibrationParams p) {
        LocalDate today = days.get(days.size() - 1).date().plusDays(1);
        List<CalibrationDay> input = days.stream().map(Day::toCalibrationDay).toList();
        return WatchCalibration.calibrate(input, today, days.get(0).date().plusDays(p.windowDays() - 1L), today.minusDays(1), p);
    }

    @Test
    void recoversAKnownWatchError() {
        WatchCalibration.Calibration c = run(series(120, 0.3), P);

        WatchCalibration.Estimate e = c.latestEstimate().orElseThrow();
        assertThat(e.factor()).isCloseTo(TRUE_FACTOR, within(0.05));
        assertThat(e.low()).isLessThan(e.factor());
        assertThat(e.high()).isGreaterThan(e.factor());
        assertThat(c.windows().stream().filter(w -> w.estimate() != null).mapToDouble(w -> w.estimate().factor()).average().orElseThrow())
                .isCloseTo(TRUE_FACTOR, within(0.04));
    }

    /** Per costruzione, sui giorni usati il bilancio corretto (prima del restringimento) e' il peso perso: che coincida non e' una conferma. */
    @Test
    void theCorrectedBalanceEqualsTheWeightTrendByConstruction() {
        WatchCalibration.Estimate e = run(series(60, 0.3), NO_PRIOR).latestEstimate().orElseThrow();

        double correctedBalance = e.meanIntake() - e.rawFactor() * e.meanWatch();
        assertThat(correctedBalance).isCloseTo(7700 * e.weightKgPerWeek() / 7, within(1e-6));
        assertThat(e.factor()).isCloseTo(e.rawFactor(), within(1e-4));
    }

    @Test
    void withoutEnoughHistoryThereIsNoEstimateNeverAFakeOne() {
        List<Day> days = series(60, 0.3);
        // solo 20 giorni di pesate
        List<Day> fewWeights = new ArrayList<>();
        for (int i = 0; i < days.size(); i++) {
            Day d = days.get(i);
            fewWeights.add(i < 40 ? new Day(d.date(), d.intake(), d.active(), d.basal(), null, null, null, null, false) : d);
        }
        WatchCalibration.Calibration c = run(fewWeights, P);

        assertThat(c.available()).isFalse();
        assertThat(c.factorOn(START.plusDays(59))).isNull();
        assertThat(c.latest().orElseThrow().gap()).isEqualTo(WatchCalibration.Gap.SHORT_WEIGHT_SPAN);
    }

    @Test
    void aSparseDiaryIsNotEnough() {
        List<Day> days = series(60, 0.3).stream().map(d -> d.date().getDayOfMonth() % 3 == 0 ? d : new Day(d.date(), null, d.active(), d.basal(),
                d.weight(), null, null, null, false)).toList();

        assertThat(run(days, P).latest().orElseThrow().gap()).isEqualTo(WatchCalibration.Gap.FEW_PAIRED_DAYS);
    }

    @Test
    void wrongWeighInsAndWaterStepsBarelyMoveTheEstimate() {
        List<Day> clean = series(90, 0.3);
        List<Day> messy = new ArrayList<>(clean);
        // pesata sbagliata (+3 kg) ogni 10 giorni, e tre giorni di +1,5 kg (glicogeno) proprio alla fine
        for (int i = 5; i < messy.size(); i += 10) {
            Day d = messy.get(i);
            messy.set(i, new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight() + 3, null, null, null, false));
        }
        for (int i = messy.size() - 3; i < messy.size(); i++) {
            Day d = messy.get(i);
            messy.set(i, new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight() + 1.5, null, null, null, false));
        }

        double cleanFactor = run(clean, P).latestEstimate().orElseThrow().factor();
        WatchCalibration.Estimate e = run(messy, P).latestEstimate().orElseThrow();

        assertThat(e.factor()).isCloseTo(cleanFactor, within(0.04));
        assertThat(e.rejectedWeighIns()).isGreaterThanOrEqualTo(3);
    }

    @Test
    void doubtfulDaysAreClassifiedAndLeftOut() {
        List<Day> days = new ArrayList<>(series(60, 0.3));
        LocalDate partial = START.plusDays(30);
        LocalDate outlier = START.plusDays(31);
        LocalDate low = START.plusDays(32);
        LocalDate flagged = START.plusDays(33);
        LocalDate excluded = START.plusDays(34);
        LocalDate noIntake = START.plusDays(35);
        days.set(30, days.get(30).with(d -> new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight(), null, 2, null, false)));
        days.set(31, days.get(31).with(d -> new Day(d.date(), d.intake(), d.active() + 4000, d.basal(), d.weight(), null, null, null, false)));
        days.set(32, days.get(32).with(d -> new Day(d.date(), 300.0, d.active(), d.basal(), d.weight(), null, null, null, false)));
        days.set(33, days.get(33).with(d -> new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight(), null, null, null, true)));
        days.set(34, days.get(34).with(d -> new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight(), null, null, true, false)));
        days.set(35, days.get(35).with(d -> new Day(d.date(), null, d.active(), d.basal(), d.weight(), null, null, null, false)));

        WatchCalibration.Calibration c = run(days, P);

        assertThat(c.uses().get(partial)).isEqualTo(WatchCalibration.DayUse.WATCH_PARTIAL);
        assertThat(c.uses().get(outlier)).isEqualTo(WatchCalibration.DayUse.ENERGY_OUTLIER);
        assertThat(c.uses().get(low)).isEqualTo(WatchCalibration.DayUse.INTAKE_LOW);
        assertThat(c.uses().get(flagged)).isEqualTo(WatchCalibration.DayUse.INTAKE_FLAGGED);
        assertThat(c.uses().get(excluded)).isEqualTo(WatchCalibration.DayUse.WATCH_EXCLUDED);
        assertThat(c.uses().get(noIntake)).isEqualTo(WatchCalibration.DayUse.NO_INTAKE);
        assertThat(c.uses().get(START.plusDays(29))).isEqualTo(WatchCalibration.DayUse.USED);
        assertThat(c.latestEstimate().orElseThrow().pairedDays()).isEqualTo(42 - 6);
    }

    /** Un giorno incluso a mano dalla persona conta anche se il consumo e' altissimo: la sua scelta vince. */
    @Test
    void aDayIncludedByThePersonIsNeverAnOutlier() {
        List<Day> days = new ArrayList<>(series(60, 0.3));
        days.set(31, days.get(31).with(d -> new Day(d.date(), d.intake(), d.active() + 4000, d.basal(), d.weight(), null, null, false, false)));

        assertThat(run(days, P).uses().get(START.plusDays(31))).isEqualTo(WatchCalibration.DayUse.USED);
    }

    @Test
    void aNoisyScaleShrinksTheFactorTowardsOne() {
        WatchCalibration.Estimate e = run(series(60, 1.5), P).latestEstimate().orElseThrow();

        assertThat(Math.abs(e.factor() - 1)).isLessThan(Math.abs(e.rawFactor() - 1));
        assertThat(e.high() - e.low()).isGreaterThan(0.1);
    }

    /** Un diario che registra meta' delle calorie darebbe un orologio che sovrastima del 60%: non e' plausibile, nessuna stima. */
    @Test
    void anImplausibleFactorIsRejected() {
        List<Day> days = series(60, 0.1).stream().map(d -> new Day(d.date(), d.intake() * 0.5, d.active(), d.basal(), d.weight(), null, null, null, false))
                .toList();

        // la regola dell'apporto basso guarda la mediana della persona: dimezzare tutto non la fa scattare
        WatchCalibration.Calibration c = run(days, P);
        assertThat(c.latest().orElseThrow().gap()).isEqualTo(WatchCalibration.Gap.IMPLAUSIBLE);
    }

    @Test
    void theFactorIsHeldOverGapsAndTheFirstEstimateCoversTheDaysBefore() {
        WatchCalibration.Calibration c = run(series(70, 0.3), P);
        LocalDate first = c.windows().stream().filter(w -> w.estimate() != null).findFirst().orElseThrow().end();
        LocalDate last = c.latestEstimate().orElseThrow().end();

        assertThat(c.factorOn(START)).isEqualByComparingTo(c.factorOn(first));
        assertThat(c.factorOn(last.plusDays(30))).isEqualByComparingTo(c.factorOn(last));
        assertThat(c.averageFactor(List.of(START, last))).isNotNull();
    }

    @Test
    void aWaistGoingTheOtherWayWidensTheBandAndAWaistInAgreementChangesNothing() {
        List<Day> base = series(60, 0.3);
        List<Day> rising = new ArrayList<>();
        List<Day> falling = new ArrayList<>();
        for (int i = 0; i < base.size(); i++) {
            Day d = base.get(i);
            Double up = i % 7 == 0 ? 90 + 0.15 * i : null;
            Double down = i % 7 == 0 ? 90 - 0.15 * i : null;
            rising.add(new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight(), up, null, null, false));
            falling.add(new Day(d.date(), d.intake(), d.active(), d.basal(), d.weight(), down, null, null, false));
        }
        WatchCalibration.Estimate without = run(base, P).latestEstimate().orElseThrow();
        WatchCalibration.Estimate agreeing = run(falling, P).latestEstimate().orElseThrow();
        WatchCalibration.Estimate disagreeing = run(rising, P).latestEstimate().orElseThrow();

        assertThat(agreeing.waistDisagrees()).isFalse();
        assertThat(agreeing.waistCmPerWeek()).isNegative();
        assertThat(agreeing.factor()).isEqualTo(without.factor());
        assertThat(disagreeing.waistDisagrees()).isTrue();
        assertThat(disagreeing.high() - disagreeing.low()).isGreaterThan(without.high() - without.low());
        assertThat(Math.abs(disagreeing.factor() - 1)).isLessThanOrEqualTo(Math.abs(without.factor() - 1));
    }

    @Test
    void theCorrectionMultipliesTheBurnedEnergyInTheBalance() {
        LocalDate day = START.plusDays(1);
        HealthDay h = new HealthDay("x", day);
        h.merge(new DayValues(day, new BigDecimal("500"), new BigDecimal("1700"), null, null, null));
        List<org.dual.resurrection.intake.domain.DayTotals> eaten = List.of(new org.dual.resurrection.intake.domain.DayTotals(day,
                new org.dual.resurrection.food.domain.Nutrients(new BigDecimal("2000"), BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO), 3));

        EnergyBalance raw = EnergyBalance.of(eaten, List.of(h), START.plusDays(5), DayQuality.Typical.NONE, ExpenditureCorrection.RAW);
        EnergyBalance corrected = EnergyBalance.of(eaten, List.of(h), START.plusDays(5), DayQuality.Typical.NONE, d -> new BigDecimal("0.9"));

        assertThat(raw.expenditure().get(day)).isEqualByComparingTo("2200");
        assertThat(raw.balance().get(day)).isEqualByComparingTo("-200");
        assertThat(corrected.expenditure().get(day)).isEqualByComparingTo("1980");
        assertThat(corrected.balance().get(day)).isEqualByComparingTo("20");
    }
}
