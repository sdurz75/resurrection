package org.dual.resurrection.intake.application;

import org.dual.resurrection.intake.domain.DayParts;
import org.dual.resurrection.intake.domain.UserDayParts;
import org.dual.resurrection.intake.port.in.IDayParts;
import org.dual.resurrection.intake.port.out.IDayPartsStore;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Le fasce orarie: quelle di configurazione ({@code app.day-parts.*}, lette una volta all'avvio: una configurazione incoerente fa fallire l'avvio, non un
 * giorno qualunque) e, per chi le ha scelte, le proprie.
 */
@Service
@EnableConfigurationProperties(DayPartsProperties.class)
public class DayPartsService implements IDayParts {

    private final DayParts defaults;
    private final IDayPartsStore store;

    DayPartsService(DayPartsProperties properties, IDayPartsStore store) {
        this.defaults = properties.toDayParts();
        this.store = store;
    }

    @Override
    @Transactional(readOnly = true)
    public DayParts current() {
        return store.findMine().map(UserDayParts::parts).orElse(defaults);
    }

    @Override
    public DayParts defaults() {
        return defaults;
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isCustomized() {
        return store.findMine().isPresent();
    }

    @Override
    @Transactional
    public DayParts save(DayParts parts) {
        UserDayParts row = store.findMine().orElseGet(store::newForMe);
        row.update(parts);
        return store.save(row).parts();
    }

    @Override
    @Transactional
    public void reset() {
        store.deleteMine();
    }
}
