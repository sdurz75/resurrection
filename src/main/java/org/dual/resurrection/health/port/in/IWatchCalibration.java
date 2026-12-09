package org.dual.resurrection.health.port.in;

import java.time.LocalDate;
import org.dual.resurrection.health.domain.CorrectionMode;
import org.dual.resurrection.health.domain.ExpenditureCorrection;
import org.dual.resurrection.health.domain.WatchCalibration;

/**
 * La calibrazione del consumo dell'orologio della persona corrente con il peso e il diario (l'algoritmo e' in {@code WatchCalibration}) e la sua scelta
 * di vedere il consumo com'e' o corretto. Dati sanitari: nessun valore nei log, negli eventi o nella chat (alla chat va solo il consumo, gia' corretto).
 */
public interface IWatchCalibration {

    /**
     * La calibrazione per mostrare i giorni fra {@code from} e {@code to}: legge da se' i dati che servono prima di {@code from} (la finestra di stima e
     * qualche settimana per tenere il fattore nei buchi), al massimo un anno di dati ({@code IIntakeAnalysis#MAX_DAYS}) contato dalla fine del periodo;
     * oggi non entra mai.
     */
    WatchCalibration.Calibration calibrate(LocalDate from, LocalDate to);

    /** La correzione da applicare ai giorni fra {@code from} e {@code to}: {@link ExpenditureCorrection#RAW} con {@code RAW} o senza una stima. */
    ExpenditureCorrection correction(LocalDate from, LocalDate to, CorrectionMode mode);

    /** La scelta della persona corrente; senza una scelta {@link CorrectionMode#CORRECTED}. */
    CorrectionMode preferred();

    /** Ricorda la scelta della persona corrente (idempotente: la stessa scelta non scrive nulla). */
    void prefer(CorrectionMode mode);
}
