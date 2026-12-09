package org.dual.resurrection.health.adapter.out.persistence;

import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.health.domain.UserWatchCorrection;
import org.dual.resurrection.health.port.out.IWatchCorrectionStore;
import org.springframework.stereotype.Component;

/** Sempre e solo la scelta del proprietario corrente ({@code ownerKey()}). */
@Component
class JpaWatchCorrectionStore implements IWatchCorrectionStore {

    private final WatchCorrectionRepository repository;
    private final IDataScope scope;

    JpaWatchCorrectionStore(WatchCorrectionRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<UserWatchCorrection> findMine() {
        return repository.findByOwnerKey(scope.ownerKey());
    }

    @Override
    public UserWatchCorrection newForMe() {
        return new UserWatchCorrection(scope.ownerKey());
    }

    @Override
    public UserWatchCorrection save(UserWatchCorrection setting) {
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
