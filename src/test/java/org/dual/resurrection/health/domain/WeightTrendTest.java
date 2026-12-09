package org.dual.resurrection.health.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;

/** La pendenza robusta: le pesate sbagliate e gli scalini brevi d'acqua non la spostano. */
class WeightTrendTest {

    private static final LocalDate START = LocalDate.of(2026, 9, 1);
    /** -0,5 kg a settimana. */
    private static final double SLOPE = -0.5 / 7;

    private static List<WeightTrend.Sample> line(int days) {
        List<WeightTrend.Sample> samples = new ArrayList<>();
        for (int i = 0; i < days; i++) {
            // rumore piccolo e deterministico, come l'acqua di tutti i giorni
            samples.add(new WeightTrend.Sample(START.plusDays(i), 80 + SLOPE * i + 0.2 * Math.sin(i * 1.7)));
        }
        return samples;
    }

    @Test
    void aCleanSeriesGivesItsSlope() {
        WeightTrend.Fit fit = WeightTrend.fit(line(42), 0.8, 7).orElseThrow();

        assertThat(fit.slopePerDay()).isCloseTo(SLOPE, within(0.005));
        assertThat(fit.rejected()).isZero();
        assertThat(fit.spanDays()).isEqualTo(41);
        assertThat(fit.standardError()).isPositive();
    }

    @Test
    void singleWrongWeighInsAreDroppedAndDoNotMoveTheSlope() {
        List<WeightTrend.Sample> samples = new ArrayList<>(line(42));
        samples.set(10, new WeightTrend.Sample(START.plusDays(10), samples.get(10).value() + 3));
        samples.set(30, new WeightTrend.Sample(START.plusDays(30), samples.get(30).value() - 2.5));

        WeightTrend.Fit fit = WeightTrend.fit(samples, 0.8, 7).orElseThrow();

        assertThat(fit.rejected()).isEqualTo(2);
        assertThat(fit.slopePerDay()).isCloseTo(SLOPE, within(0.005));
    }

    /** Tre giorni di +1,5 kg (ricarica di glicogeno) a fine finestra: una differenza fra estremi direbbe che non si e' perso nulla. */
    @Test
    void aShortWaterStepAtTheEndOfTheWindowBarelyCounts() {
        List<WeightTrend.Sample> samples = new ArrayList<>(line(42));
        for (int i = 39; i < 42; i++) {
            samples.set(i, new WeightTrend.Sample(START.plusDays(i), samples.get(i).value() + 1.5));
        }

        WeightTrend.Fit fit = WeightTrend.fit(samples, 0.8, 7).orElseThrow();

        assertThat(fit.slopePerDay()).isCloseTo(SLOPE, within(0.01));
    }

    @Test
    void sparseWeighInsWithGapsStillGiveTheSlope() {
        List<WeightTrend.Sample> samples = line(60).stream().filter(s -> s.date().getDayOfMonth() % 4 == 0).toList();

        WeightTrend.Fit fit = WeightTrend.fit(samples, 0.8, 7).orElseThrow();

        assertThat(fit.slopePerDay()).isCloseTo(SLOPE, within(0.005));
    }

    @Test
    void tooFewOrTooCloseMeasuresGiveNothing() {
        assertThat(WeightTrend.fit(line(2), 0.8, 7)).isEmpty();
        assertThat(WeightTrend.fit(line(5), 0.8, 7)).isEmpty();
    }
}
