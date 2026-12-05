package org.dual.resurrection.health.adapter.out.persistence;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.health.domain.HealthDay;
import org.dual.resurrection.health.domain.HealthWorkout;
import org.dual.resurrection.health.port.out.IHealthStore;
import org.springframework.stereotype.Component;

/** Sempre e solo i dati del proprietario corrente ({@code ownerKey()}), anche per chi vede tutto: sono dati sanitari personali. */
@Component
class JpaHealthStore implements IHealthStore {

    private final HealthDayRepository days;
    private final HealthWorkoutRepository workouts;
    private final IDataScope scope;

    JpaHealthStore(HealthDayRepository days, HealthWorkoutRepository workouts, IDataScope scope) {
        this.days = days;
        this.workouts = workouts;
        this.scope = scope;
    }

    @Override
    public List<HealthDay> days(LocalDate from, LocalDate to) {
        return days.findByOwnerKeyAndLocalDateBetweenOrderByLocalDate(scope.ownerKey(), from, to);
    }

    @Override
    public List<HealthDay> daysOn(Collection<LocalDate> dates) {
        return dates.isEmpty() ? List.of() : days.findByOwnerKeyAndLocalDateIn(scope.ownerKey(), dates);
    }

    @Override
    public HealthDay newDay(LocalDate date) {
        return new HealthDay(scope.ownerKey(), date);
    }

    @Override
    public HealthDay saveDay(HealthDay day) {
        return days.save(day);
    }

    @Override
    public List<HealthWorkout> workouts(java.time.Instant from, java.time.Instant to) {
        return workouts.findByOwnerKeyAndStartAtGreaterThanEqualAndStartAtLessThanOrderByStartAtDesc(scope.ownerKey(), from, to);
    }

    @Override
    public List<HealthWorkout> workoutsWithIds(Collection<String> externalIds) {
        return externalIds.isEmpty() ? List.of() : workouts.findByOwnerKeyAndExternalIdIn(scope.ownerKey(), externalIds);
    }

    @Override
    public HealthWorkout newWorkout(String externalId) {
        return new HealthWorkout(scope.ownerKey(), externalId);
    }

    @Override
    public HealthWorkout saveWorkout(HealthWorkout workout) {
        return workouts.save(workout);
    }

    @Override
    public Optional<java.time.Instant> firstWorkoutAt() {
        return Optional.ofNullable(workouts.firstStart(scope.ownerKey()));
    }

    @Override
    public void reassignOwner(String from, String to) {
        days.reassignOwner(from, to);
        workouts.reassignOwner(from, to);
    }

    @Override
    public void deleteByOwner(String owner) {
        days.deleteByOwner(owner);
        workouts.deleteByOwner(owner);
    }
}
