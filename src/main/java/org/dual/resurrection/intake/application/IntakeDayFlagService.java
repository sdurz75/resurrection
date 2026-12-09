package org.dual.resurrection.intake.application;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;
import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.IntakeDayFlag;
import org.dual.resurrection.intake.port.in.IIntakeDayFlags;
import org.dual.resurrection.intake.port.in.IUserZone;
import org.dual.resurrection.intake.port.out.IIntakeDayFlagStore;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** I giorni segnati incompleti; seguono la vita degli utenti come gli altri dati del diario (vedi {@code IntakeOwnership}). */
@Service
public class IntakeDayFlagService implements IIntakeDayFlags {

    private final IIntakeDayFlagStore store;
    private final IUserZone zone;
    private final Clock clock;

    @Autowired
    public IntakeDayFlagService(IIntakeDayFlagStore store, IUserZone zone) {
        this(store, zone, Clock.systemUTC());
    }

    IntakeDayFlagService(IIntakeDayFlagStore store, IUserZone zone, Clock clock) {
        this.store = store;
        this.zone = zone;
        this.clock = clock;
    }

    @Override
    @Transactional(readOnly = true)
    public Set<LocalDate> incomplete(LocalDate from, LocalDate to) {
        return store.mine(from, to).stream().filter(IntakeDayFlag::isIncomplete).map(IntakeDayFlag::getLocalDate).collect(Collectors.toUnmodifiableSet());
    }

    @Override
    @Transactional(readOnly = true)
    public boolean isIncomplete(LocalDate date) {
        return store.findMine(date).map(IntakeDayFlag::isIncomplete).orElse(false);
    }

    @Override
    @Transactional
    public void setIncomplete(LocalDate date, boolean incomplete) {
        if (date.isAfter(LocalDate.now(clock.withZone(zone.zone())))) {
            return;
        }
        IntakeDayFlag flag = store.findMine(date).orElseGet(() -> store.newForMe(date));
        flag.mark(incomplete);
        store.save(flag);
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
