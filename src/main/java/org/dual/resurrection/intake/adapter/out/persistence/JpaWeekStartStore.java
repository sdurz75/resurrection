package org.dual.resurrection.intake.adapter.out.persistence;

import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserWeekStart;
import org.dual.resurrection.intake.port.out.IWeekStartStore;
import org.springframework.stereotype.Component;

/** Sempre e solo la scelta del proprietario corrente ({@code ownerKey()}). */
@Component
class JpaWeekStartStore implements IWeekStartStore {

    private final WeekStartRepository repository;
    private final IDataScope scope;

    JpaWeekStartStore(WeekStartRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<UserWeekStart> findMine() {
        return repository.findByOwnerKey(scope.ownerKey());
    }

    @Override
    public UserWeekStart newForMe() {
        return new UserWeekStart(scope.ownerKey());
    }

    @Override
    public UserWeekStart save(UserWeekStart setting) {
        return repository.save(setting);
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
