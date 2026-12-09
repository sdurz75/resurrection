package org.dual.resurrection.intake.adapter.out.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.intake.domain.IntakeDayFlag;
import org.dual.resurrection.intake.port.out.IIntakeDayFlagStore;
import org.springframework.stereotype.Component;

/** Sempre e solo i segni del proprietario corrente ({@code ownerKey()}). */
@Component
class JpaIntakeDayFlagStore implements IIntakeDayFlagStore {

    private final IntakeDayFlagRepository repository;
    private final IDataScope scope;

    JpaIntakeDayFlagStore(IntakeDayFlagRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Optional<IntakeDayFlag> findMine(LocalDate date) {
        return repository.findByOwnerKeyAndLocalDate(scope.ownerKey(), date);
    }

    @Override
    public List<IntakeDayFlag> mine(LocalDate from, LocalDate to) {
        return repository.findByOwnerKeyAndLocalDateBetween(scope.ownerKey(), from, to);
    }

    @Override
    public IntakeDayFlag newForMe(LocalDate date) {
        return new IntakeDayFlag(scope.ownerKey(), date);
    }

    @Override
    public IntakeDayFlag save(IntakeDayFlag flag) {
        return repository.save(flag);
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
