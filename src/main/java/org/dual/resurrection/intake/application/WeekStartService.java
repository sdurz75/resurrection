package org.dual.resurrection.intake.application;

import java.time.DayOfWeek;
import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserWeekStart;
import org.dual.resurrection.intake.port.in.IWeekStart;
import org.dual.resurrection.intake.port.out.IWeekStartStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Il primo giorno della settimana di ciascun utente; segue la vita degli utenti come gli altri dati del diario (vedi {@code GoalOwnership}). */
@Service
public class WeekStartService implements IWeekStart {

    private final IWeekStartStore store;

    public WeekStartService(IWeekStartStore store) {
        this.store = store;
    }

    @Override
    @Transactional(readOnly = true)
    public DayOfWeek firstDay() {
        return store.findMine().map(UserWeekStart::firstDay).orElse(DEFAULT);
    }

    @Override
    @Transactional
    public void configure(DayOfWeek day) {
        UserWeekStart row = store.findMine().orElseGet(store::newForMe);
        row.update(day);
        store.save(row);
    }

    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
    }

    @EventListener
    @Order(50)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
    }
}
