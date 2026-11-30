package org.dual.resurrection.goal.port.in;

import org.dual.resurrection.goal.domain.GoalTargets;

/** Gli obiettivi giornalieri della persona corrente (sempre e solo i suoi). */
public interface IGoals {

    /** Gli obiettivi; {@code GoalTargets.NONE} se non ne ha. */
    GoalTargets current();

    /** Salva (crea o sostituisce) gli obiettivi; un valore nullo toglie quell'obiettivo. Rifiuta valori non positivi o fuori scala. */
    GoalTargets save(GoalTargets targets);
}
