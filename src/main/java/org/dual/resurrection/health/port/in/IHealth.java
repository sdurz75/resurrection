package org.dual.resurrection.health.port.in;

import java.io.InputStream;
import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.dual.resurrection.health.domain.ImportSummary;
import org.dual.resurrection.health.domain.TrainingLoad;

/**
 * I dati di salute della persona corrente (sempre e solo i suoi), importati da Apple Health. Dati sanitari: mai nei log, negli eventi o nei toast.
 */
public interface IHealth {

    /**
     * Importa un export JSON di Health Auto Export (letto in streaming, non conservato). Idempotente e per campo: reimportare aggiorna; una metrica assente nel
     * file non tocca il valore salvato. Un file illeggibile e' {@code HealthImportException}.
     */
    ImportSummary importAutoExport(InputStream json);

    /** I giorni del periodo che hanno dati, in ordine di data. */
    List<HealthDay> days(LocalDate from, LocalDate to);

    /** Gli allenamenti del periodo, dal piu' recente. */
    List<HealthWorkout> workouts(LocalDate from, LocalDate to);

    /** I valori tipici della persona (mediane degli ultimi 60 giorni), riferimento per riconoscere le giornate parziali. */
    org.dual.resurrection.health.domain.DayQuality.Typical typical();

    /** La scelta per un giorno: {@code true} escluso, {@code false} incluso, {@code null} automatico. Un giorno senza dati e' un no-op. */
    void setExclusion(LocalDate date, Boolean excluded);

    /** Il carico di allenamento stimato ad oggi (7 giorni contro 28). */
    TrainingLoad trainingLoad();
}
