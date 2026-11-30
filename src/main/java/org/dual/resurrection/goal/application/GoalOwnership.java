package org.dual.resurrection.goal.application;

import com.trenolab.hexa.core.authz.domain.MultiUserEnabledEvent;
import com.trenolab.hexa.core.authz.domain.UserDeletedEvent;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.goal.port.out.IGoalStore;
import org.springframework.context.event.EventListener;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Gli obiettivi seguono la vita degli utenti, come gli altri dati del diario (vedi {@code FoodOwnership}). */
@Component
class GoalOwnership {

    private final IGoalStore store;

    GoalOwnership(IGoalStore store) {
        this.store = store;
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
