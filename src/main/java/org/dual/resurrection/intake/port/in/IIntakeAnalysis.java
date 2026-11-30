package org.dual.resurrection.intake.port.in;

import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.WindowAnalysis;

/**
 * Le analisi del diario della persona corrente (sempre e solo i suoi dati). Un periodo non valido (inizio dopo la fine, nel futuro, oltre
 * {@link #MAX_DAYS} giorni) e' {@code IntakeRejectedException}.
 */
public interface IIntakeAnalysis {

    int MAX_DAYS = 366;

    WindowAnalysis analyze(LocalDate from, LocalDate to);

    /** Gli ultimi {@code days} giorni, oggi compreso. */
    WindowAnalysis lastDays(int days);

    /**
     * I giorni consecutivi con almeno una registrazione, contati all'indietro da oggi; se oggi non c'e' ancora nulla, da ieri (la serie non si rompe al
     * mattino).
     */
    int currentStreak();

    /** Le registrazioni del periodo, in ordine di orario (per l'export); stessi limiti di {@link #analyze}. */
    List<Intake> entries(LocalDate from, LocalDate to);
}
