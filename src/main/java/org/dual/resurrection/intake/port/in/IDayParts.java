package org.dual.resurrection.intake.port.in;

import org.dual.resurrection.intake.domain.DayParts;

/** Le fasce orarie delle parti del giorno (mattina, pranzo, pomeriggio, sera): UNA sola fonte per la pagina Oggi e per la chat. */
public interface IDayParts {

    DayParts current();
}
