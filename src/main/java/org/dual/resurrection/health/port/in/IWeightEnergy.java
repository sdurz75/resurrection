package org.dual.resurrection.health.port.in;

import java.time.LocalDate;
import org.dual.resurrection.health.domain.WeightEnergyLink;

/**
 * Quanto il peso della persona corrente segue le calorie che mangia (l'algoritmo e' in {@code WeightEnergyLink}). Dati sanitari: nessun valore nei log,
 * negli eventi o nei toast. Un periodo non valido (inizio dopo la fine, nel futuro, oltre {@code IIntakeAnalysis#MAX_DAYS} giorni) e'
 * {@code IntakeRejectedException}; oggi non entra mai (e' in corso).
 */
public interface IWeightEnergy {

    /** La lettura di [{@code from}, {@code to}]; senza dati sufficienti ogni lettura porta il suo motivo, mai un valore inventato. */
    WeightEnergyLink.Result link(LocalDate from, LocalDate to);
}
