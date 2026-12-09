package org.dual.resurrection.health.application;

import org.dual.resurrection.health.domain.CalibrationParams;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * {@code app.watch-calibration.*}: le soglie della calibrazione dell'orologio ({@code CalibrationParams}, spiegate in {@code WatchCalibration}). Una chiave
 * assente vale quanto {@code CalibrationParams#DEFAULTS}. Soglie, non parametri di deploy: nessuna variabile d'ambiente.
 */
@ConfigurationProperties("app.watch-calibration")
record WatchCalibrationProperties(Integer windowDays, Double kcalPerKg, Integer minWeightSpanDays, Integer minWeighIns, Integer minPairedDays,
                                  Double minPairedShare, Integer minPairDays, Double weightMinDeviation, Double waistMinDeviation, Double minIntakeShare,
                                  Double energyOutlierSigmas, Double priorSd, Double minFactor, Double maxFactor, Integer minWaistSamples,
                                  Integer minWaistSpanDays, Double waistWeightKgWeek, Double waistCmWeek) {

    CalibrationParams toParams() {
        CalibrationParams d = CalibrationParams.DEFAULTS;
        CalibrationParams p = new CalibrationParams(or(windowDays, d.windowDays()), or(kcalPerKg, d.kcalPerKg()), or(minWeightSpanDays, d.minWeightSpanDays()),
                or(minWeighIns, d.minWeighIns()), or(minPairedDays, d.minPairedDays()), or(minPairedShare, d.minPairedShare()), or(minPairDays, d.minPairDays()),
                or(weightMinDeviation, d.weightMinDeviation()), or(waistMinDeviation, d.waistMinDeviation()), or(minIntakeShare, d.minIntakeShare()),
                or(energyOutlierSigmas, d.energyOutlierSigmas()), or(priorSd, d.priorSd()), or(minFactor, d.minFactor()), or(maxFactor, d.maxFactor()),
                or(minWaistSamples, d.minWaistSamples()), or(minWaistSpanDays, d.minWaistSpanDays()), or(waistWeightKgWeek, d.waistWeightKgWeek()),
                or(waistCmWeek, d.waistCmWeek()));
        if (p.windowDays() < 14 || p.minFactor() >= 1 || p.maxFactor() <= 1 || p.kcalPerKg() <= 0 || p.priorSd() <= 0) {
            throw new IllegalArgumentException("watch calibration: app.watch-calibration is not consistent (window >= 14, min-factor < 1 < max-factor, positive kcal-per-kg and prior-sd)");
        }
        return p;
    }

    private static int or(Integer value, int fallback) {
        return value == null ? fallback : value;
    }

    private static double or(Double value, double fallback) {
        return value == null ? fallback : value;
    }
}
