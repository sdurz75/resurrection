package org.dual.resurrection.meal.application;

import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.meal.port.out.IMealStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * I pasti seguono la vita degli utenti (regola di {@code IDataScope}, come {@code SecretOwnership} del core): accesa la multiutenza le righe
 * {@code local} passano all'amministratore che l'ha accesa; un utente cancellato porta via le sue, nella stessa transazione. L'ordine fra le slice
 * rispetta le FK: pasti, proposte e consumi prima dei cibi.
 */
@Component
class MealOwnership {

    private final IMealStore store;

    MealOwnership(IMealStore store) {
        this.store = store;
    }

    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
    }

    @EventListener
    @Order(10)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
    }
}
