package org.dual.resurrection.goal.adapter.out.persistence;

import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.goal.domain.Goal;
import org.dual.resurrection.goal.port.out.IGoalStore;
import org.springframework.stereotype.Component;

/** Sempre e solo gli obiettivi del proprietario corrente ({@code ownerKey()}): anche l'amministratore ha i suoi, mai quelli di un altro. */
@Component
class JpaGoalStore implements IGoalStore {

    private final GoalRepository repository;
    private final IDataScope scope;

    JpaGoalStore(GoalRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<Goal> findMine() {
        return repository.findByOwnerKey(scope.ownerKey());
    }

    @Override
    public Goal newForMe() {
        return new Goal(scope.ownerKey());
    }

    @Override
    public Goal save(Goal goal) {
        return repository.save(goal);
    }

    @Override
    public void reassignOwner(String from, String to) {
        repository.reassignOwner(from, to);
    }

    @Override
    public void deleteByOwner(String owner) {
        repository.deleteByOwner(owner);
    }
}
