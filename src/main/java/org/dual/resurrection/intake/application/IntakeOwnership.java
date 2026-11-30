package org.dual.resurrection.intake.application;

import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.port.out.IIntakeStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * I consumi seguono la vita degli utenti (regola di {@code IDataScope}, come {@code SecretOwnership} del core): accesa la multiutenza le righe
 * {@code local} passano all'amministratore che l'ha accesa; un utente cancellato porta via le sue, nella stessa transazione. L'ordine fra le slice
 * rispetta le FK: pasti, proposte e consumi prima dei cibi.
 */
@Component
class IntakeOwnership {

    private final IIntakeStore store;

    IntakeOwnership(IIntakeStore store) {
        this.store = store;
    }

    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
    }

    @EventListener
    @Order(30)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
    }
}
