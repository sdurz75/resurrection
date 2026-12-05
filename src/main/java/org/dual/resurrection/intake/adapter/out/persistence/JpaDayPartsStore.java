package org.dual.resurrection.intake.adapter.out.persistence;

import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.UserDayParts;
import org.dual.resurrection.intake.port.out.IDayPartsStore;
import org.springframework.stereotype.Component;

/** Sempre e solo le fasce del proprietario corrente ({@code ownerKey()}): mai quelle di un altro. */
@Component
class JpaDayPartsStore implements IDayPartsStore {

    private final DayPartsRepository repository;
    private final IDataScope scope;

    JpaDayPartsStore(DayPartsRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<UserDayParts> findMine() {
        return repository.findByOwnerKey(scope.ownerKey());
    }

    @Override
    public UserDayParts newForMe() {
        return new UserDayParts(scope.ownerKey());
    }

    @Override
    public UserDayParts save(UserDayParts parts) {
        return repository.save(parts);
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
