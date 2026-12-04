package org.dual.resurrection.intake.application;

import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;

/** Le fasce orarie lette da {@code app.day-parts.*} una volta all'avvio: una configurazione incoerente fa fallire l'avvio, non un giorno qualunque. */
@Service
@EnableConfigurationProperties(DayPartsProperties.class)
public class DayPartsService implements IDayParts {

    private final DayParts parts;

    DayPartsService(DayPartsProperties properties) {
        this.parts = properties.toDayParts();
    }

    @Override
    public DayParts current() {
        return parts;
    }
}
