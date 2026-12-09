package org.dual.resurrection.health.domain;

/**
 * Le soglie della calibrazione dell'orologio ({@code WatchCalibration}); i valori di {@link #DEFAULTS} sono spiegati la'. Si cambiano dalle proprieta'
 * {@code app.watch-calibration.*}.
 *
 * @param windowDays          giorni della finestra di stima (finisce nel giorno della stima)
 * @param kcalPerKg           energia di un kg di peso corporeo (tessuto misto grasso/magro)
 * @param minWeightSpanDays   giorni minimi fra la prima e l'ultima pesata buona della finestra
 * @param minWeighIns         pesate buone minime nella finestra
 * @param minPairedDays       giorni minimi con apporto e consumo entrambi validi
 * @param minPairedShare      quota minima della finestra coperta da quei giorni
 * @param minPairDays         distanza minima fra due pesate per entrare nella pendenza di Theil–Sen
 * @param weightMinDeviation  sotto questa distanza (kg) dalla mediana delle vicine una pesata non si scarta mai
 * @param waistMinDeviation   idem per il giro vita (cm)
 * @param minIntakeShare      sotto questa quota della mediana dell'apporto un giorno del diario sembra incompleto
 * @param energyOutlierSigmas un consumo oltre mediana + questo numero di deviazioni robuste e' anomalo
 * @param priorSd             deviazione standard a priori del fattore attorno a 1 (restringimento)
 * @param minFactor           fattore minimo plausibile
 * @param maxFactor           fattore massimo plausibile
 * @param minWaistSamples     misure di giro vita minime per il controllo di coerenza
 * @param minWaistSpanDays    giorni minimi fra la prima e l'ultima di quelle misure
 * @param waistWeightKgWeek   oltre questa variazione di peso (kg/settimana) si guarda se il giro vita va nello stesso verso
 * @param waistCmWeek         variazione di giro vita in verso opposto (cm/settimana) che rende discordanti peso e giro vita
 */
public record CalibrationParams(int windowDays, double kcalPerKg, int minWeightSpanDays, int minWeighIns, int minPairedDays, double minPairedShare,
                                int minPairDays, double weightMinDeviation, double waistMinDeviation, double minIntakeShare, double energyOutlierSigmas,
                                double priorSd, double minFactor, double maxFactor, int minWaistSamples, int minWaistSpanDays, double waistWeightKgWeek,
                                double waistCmWeek) {

    public static final CalibrationParams DEFAULTS = new CalibrationParams(42, 7700, 28, 12, 20, 0.5, 7, 0.8, 1.5, 0.5, 4.0, 0.15, 0.70, 1.30, 4, 21, 0.25,
            0.5);
}
