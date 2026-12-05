package org.dual.resurrection.intake.port.in;

import org.dual.resurrection.intake.domain.DayParts;

/**
 * Le fasce orarie delle parti del giorno (mattina, pranzo, pomeriggio, sera): UNA sola fonte per la pagina Oggi e per la chat. Sono personali: quelle scelte
 * dalla persona corrente o, se non ne ha scelte, quelle di configurazione ({@code app.day-parts.*}). Gli orari sono nel fuso del browser ({@code IUserZone}).
 */
public interface IDayParts {

    /** Le fasce della persona corrente: le sue o, senza, quelle di configurazione. */
    DayParts current();

    /** Le fasce di configurazione ({@code app.day-parts.*}), valide per chi non ha scelto le proprie. */
    DayParts defaults();

    /** Vero se la persona corrente ha scelto le proprie fasce. */
    boolean isCustomized();

    /** Salva le fasce della persona corrente (la coerenza degli orari e' garantita da {@code DayParts}). */
    DayParts save(DayParts parts);

    /** Toglie le fasce personali: tornano quelle di configurazione. */
    void reset();
}
