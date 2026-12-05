package org.dual.resurrection.intake.adapter.out.persistence;

import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserZoneSetting;
import org.dual.resurrection.intake.port.out.IUserZoneStore;
import org.springframework.stereotype.Component;

/** Sempre e solo il fuso del proprietario corrente ({@code ownerKey()}). */
@Component
class JpaUserZoneStore implements IUserZoneStore {

    private final UserZoneRepository repository;
    private final IDataScope scope;

    JpaUserZoneStore(UserZoneRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<UserZoneSetting> findMine() {
        return repository.findByOwnerKey(scope.ownerKey());
    }

    @Override
    public UserZoneSetting newForMe() {
        return new UserZoneSetting(scope.ownerKey());
    }

    @Override
    public UserZoneSetting save(UserZoneSetting setting) {
        return repository.save(setting);
    }

    @Override
    public void deleteMine() {
        repository.deleteByOwner(scope.ownerKey());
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
