package org.dual.resurrection.health.application;

import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** I dati di salute seguono la vita degli utenti, come il resto del diario (vedi {@code FoodOwnership}). */
@Component
class HealthOwnership {

    private final IHealthStore store;

    HealthOwnership(IHealthStore store) {
        this.store = store;
    }

    @EventListener
    @Transactional
    void onMultiUserEnabled(MultiUserEnabledEvent event) {
        store.reassignOwner(IDataScope.LOCAL_OWNER, event.userId());
    }

    @EventListener
    @Order(60)
    @Transactional
    void onUserDeleted(UserDeletedEvent event) {
        store.deleteByOwner(event.userId());
    }
}
