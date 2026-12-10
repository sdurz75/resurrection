package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.function.IntToDoubleFunction;
import org.junit.jupiter.api.Test;

/** Il legame peso-calorie su serie costruite: cosa legge quando il peso segue l'apporto, e quando i dati non bastano. */
class WeightEnergyLinkTest {

    private static final LocalDate START = LocalDate.of(2026, 9, 1);
    private static final CalibrationParams P = CalibrationParams.DEFAULTS;
    private static final double BURN = 2300;
    /**
     * Apporto medio di ogni settimana, con cambi che durano: una coppia usa la media di due settimane consecutive, quindi un'alternanza settimana per
     * settimana si annullerebbe (e il segnale scenderebbe al livello del rumore dell'acqua).
     */
    private static final double[] WEEK_INTAKE = {2000, 2100, 2800, 2900, 2000, 1900, 2700, 2800, 2300, 2200, 1800, 1900};

    private static double intake(int day) {
        return WEEK_INTAKE[(day / 7) % WEEK_INTAKE.length];
    }

    /** Un peso che segue davvero l'energia: ogni giorno somma (apporto - consumo vero) / 7700 kg, con un rumore piccolo. {@code watchFactor} sbaglia l'orologio. */
    private static List<WeightEnergyLink.Day> series(int days, double watchFactor, IntToDoubleFunction eaten) {
        List<WeightEnergyLink.Day> list = new ArrayList<>();
        double weight = 80;
        for (int i = 0; i < days; i++) {
            weight += (eaten.applyAsDouble(i) - BURN) / 7700;
            list.add(new WeightEnergyLink.Day(START.plusDays(i), eaten.applyAsDouble(i), weight + 0.15 * Math.sin(i * 1.7), BURN * watchFactor));
        }
        return list;
    }

    private static WeightEnergyLink.Result run(List<WeightEnergyLink.Day> days) {
        return WeightEnergyLink.analyze(START, START.plusDays(days.size() - 1L), days, P);
    }

    @Test
    void whenTheWeightFollowsTheIntakeTheCorrelationIsStrongAndTheSlopeIsNearThePhysicalOne() {
        WeightEnergyLink.Result r = run(series(84, 1.0, WeightEnergyLinkTest::intake));

        assertThat(r.correlation()).isNotNull();
        assertThat(r.correlation().pairs()).isEqualTo(11);
        assertThat(r.correlation().spearman()).isGreaterThan(0.8);
        // 7 · 100 / 7700 = 0,09 kg a settimana per +100 kcal al giorno
        assertThat(r.correlation().kgPerWeekPer100Kcal()).isCloseTo(0.09, within(0.03));
        assertThat(r.loggedDays()).isEqualTo(84);
        assertThat(r.meanIntake()).isCloseTo(java.util.Arrays.stream(WEEK_INTAKE).average().orElseThrow(), within(1.0));
    }

    @Test
    void aWatchThatOverstatesTheBurnShowsUpAsAGapBetweenTheDiaryAndTheWeight() {
        // l'orologio dice il 20% in piu' del consumo vero: i registri vedono un deficit piu' grande di quello che il peso conferma
        WeightEnergyLink.Result r = run(series(84, 1.2, WeightEnergyLinkTest::intake));

        WeightEnergyLink.Balance b = r.balance();
        assertThat(b).isNotNull();
        assertThat(b.days()).isEqualTo(84);
        assertThat(b.meanBurn()).isCloseTo(BURN * 1.2, within(1.0));
        assertThat(b.gap()).isCloseTo(-0.2 * BURN, within(150.0));
    }

    @Test
    void anAccurateWatchLeavesNoGap() {
        WeightEnergyLink.Result r = run(series(84, 1.0, WeightEnergyLinkTest::intake));

        assertThat(r.balance().gap()).isCloseTo(0, within(150.0));
        assertThat(r.trend().kgPerWeek()).isCloseTo((r.meanIntake() - BURN) * 7 / 7700, within(0.15));
    }

    @Test
    void anEmptyPeriodHasNoCompleteDay() {
        WeightEnergyLink.Result r = WeightEnergyLink.analyze(START, START, List.of(), P);

        assertThat(r.trendGap()).isEqualTo(WeightEnergyLink.Gap.NO_COMPLETE_DAYS);
        assertThat(r.correlationGap()).isEqualTo(WeightEnergyLink.Gap.NO_COMPLETE_DAYS);
        assertThat(r.trend()).isNull();
        assertThat(r.correlation()).isNull();
    }

    @Test
    void withFewWeighInsThereIsNoTrendNorCorrelationAndTheAverageIntakeStillComes() {
        List<WeightEnergyLink.Day> days = new ArrayList<>();
        for (int i = 0; i < 84; i++) {
            days.add(new WeightEnergyLink.Day(START.plusDays(i), 2200.0, i % 28 == 0 ? 80.0 : null, BURN));
        }

        WeightEnergyLink.Result r = run(days);

        assertThat(r.trendGap()).isEqualTo(WeightEnergyLink.Gap.FEW_WEIGH_INS);
        assertThat(r.correlationGap()).isEqualTo(WeightEnergyLink.Gap.FEW_WEIGH_INS);
        assertThat(r.balance()).isNull();
        assertThat(r.meanIntake()).isEqualTo(2200.0);
    }

    @Test
    void weighInsThatCoverTooFewDaysAreNotATrend() {
        List<WeightEnergyLink.Day> days = new ArrayList<>();
        for (int i = 0; i < 84; i++) {
            days.add(new WeightEnergyLink.Day(START.plusDays(i), 2200.0, i < 10 ? 80.0 - i * 0.05 : null, BURN));
        }

        assertThat(run(days).trendGap()).isEqualTo(WeightEnergyLink.Gap.SHORT_WEIGHT_SPAN);
    }

    @Test
    void aDiaryWithTooFewDaysGivesNoAverageNorCorrelation() {
        // solo 5 giorni registrati; i giorni segnati incompleti arrivano qui come «non registrati» (eaten nullo)
        WeightEnergyLink.Result r = run(series(84, 1.0, i -> i < 5 ? 2000 : Double.NaN).stream()
                .map(d -> d.eaten() != null && Double.isNaN(d.eaten()) ? new WeightEnergyLink.Day(d.date(), null, d.weightKg(), d.burned()) : d).toList());

        assertThat(r.loggedDays()).isEqualTo(5);
        assertThat(r.meanIntake()).isNull();
        assertThat(r.correlationGap()).isEqualTo(WeightEnergyLink.Gap.FEW_LOGGED_DAYS);
        assertThat(r.balance()).isNull();
    }

    @Test
    void tooFewWeeksWithBothIntakeAndWeightGiveNoCorrelation() {
        // 5 settimane: al massimo 4 coppie, sotto la soglia
        WeightEnergyLink.Result r = run(series(35, 1.0, WeightEnergyLinkTest::intake));

        assertThat(r.correlation()).isNull();
        assertThat(r.correlationGap()).isEqualTo(WeightEnergyLink.Gap.FEW_WEEKS);
        assertThat(r.trend()).isNotNull();
    }

    @Test
    void anIntakeThatNeverChangesHasNothingToCorrelateWith() {
        WeightEnergyLink.Result r = run(series(84, 1.0, i -> 2300));

        assertThat(r.correlation()).isNull();
        assertThat(r.correlationGap()).isEqualTo(WeightEnergyLink.Gap.FEW_WEEKS);
    }

    @Test
    void aWrongWeighInIsDroppedAndDoesNotMoveTheTrend() {
        List<WeightEnergyLink.Day> days = new ArrayList<>(series(84, 1.0, i -> 2300));
        WeightEnergyLink.Day d = days.get(40);
        days.set(40, new WeightEnergyLink.Day(d.date(), d.eaten(), d.weightKg() + 4, d.burned()));

        WeightEnergyLink.Trend t = run(days).trend();

        assertThat(t.rejected()).isEqualTo(1);
        assertThat(t.kgPerWeek()).isCloseTo(0, within(0.1));
    }

    @Test
    void spearmanIsOneOnAnyIncreasingRelationAndAveragesTheRanksOfTies() {
        assertThat(WeightEnergyLink.spearman(new double[] {1, 2, 3, 4}, new double[] {1, 10, 100, 1000})).isCloseTo(1.0, within(1e-9));
        assertThat(WeightEnergyLink.spearman(new double[] {1, 2, 3, 4}, new double[] {4, 3, 2, 1})).isCloseTo(-1.0, within(1e-9));
        assertThat(WeightEnergyLink.spearman(new double[] {1, 1, 2, 2}, new double[] {1, 2, 3, 4})).isCloseTo(0.894, within(0.001));
        assertThat(WeightEnergyLink.spearman(new double[] {5, 5, 5}, new double[] {1, 2, 3})).isNaN();
    }
}
