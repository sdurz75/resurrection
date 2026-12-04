package org.dual.resurrection.intake.adapter.out.persistence;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.FoodShare;
import org.dual.resurrection.intake.domain.Intake;
import org.springframework.data.domain.PageRequest;
import org.dual.resurrection.intake.port.out.IIntakeStore;
import org.springframework.stereotype.Component;

@Component
class JpaIntakeStore implements IIntakeStore {

    private final IntakeRepository repository;
    private final IDataScope scope;

    JpaIntakeStore(IntakeRepository repository, IDataScope scope) {
        this.repository = repository;
        this.scope = scope;
    }

    @Override
    public Intake save(Intake intake) {
        return repository.save(intake);
    }

    @Override
    public List<Intake> findByDate(LocalDate date) {
        return repository.findVisibleByDate(date, owner());
    }

    @Override
    public List<Intake> findBetween(LocalDate from, LocalDate to) {
        return repository.findBetween(from, to, owner());
    }

    @Override
    public Optional<Intake> findById(long id) {
        return repository.findVisibleById(id, owner());
    }

    @Override
    public List<Intake> findByFoodBetween(long foodId, LocalDate from, LocalDate to) {
        return repository.findByFoodBetween(foodId, from, to, owner());
    }

    @Override
    public void delete(Intake intake) {
        repository.delete(intake);
    }

    @Override
    public List<DayTotals> totalsByDay(LocalDate from, LocalDate to) {
        return repository.totalsByDay(owner(), from, to).stream()
                .map(d -> new DayTotals(d.date(), new Nutrients(d.kcal(), d.protein(), d.carbs(), d.fat(), d.satFat(), d.fiber()), d.entries().intValue())).toList();
    }

    @Override
    public List<FoodShare> topFoods(LocalDate from, LocalDate to, int limit) {
        return repository.topFoods(owner(), from, to, PageRequest.of(0, limit)).stream().map(f -> new FoodShare(f.name(), f.kcal(), f.times())).toList();
    }

    @Override
    public List<Long> recentMealIds(int limit) {
        return repository.recentMealIds(owner(), PageRequest.of(0, limit));
    }

    @Override
    public List<Intake> recentFoodEntries(int limit) {
        // l'ultima registrazione di ciascun cibo (fuori dai pasti), dalla piu' recente: da li' si legge l'ultima quantita'
        java.util.Map<Long, Intake> latest = new java.util.LinkedHashMap<>();
        for (Intake entry : repository.recentStandalone(owner(), PageRequest.of(0, limit * 10))) {
            latest.putIfAbsent(entry.getFoodId(), entry);
            if (latest.size() >= limit) {
                break;
            }
        }
        return List.copyOf(latest.values());
    }

    @Override
    public List<LocalDate> loggedDaysSince(LocalDate from) {
        return repository.loggedDaysSince(owner(), from);
    }

    @Override
    public void reassignOwner(String from, String to) {
        repository.reassignOwner(from, to);
    }

    /** Le righe dipendenti (porzioni, voci) se ne vanno con la cascata del database. */
    @Override
    public void deleteByOwner(String owner) {
        repository.deleteByOwner(owner);
    }

    /**
     * Il diario e' PERSONALE: si legge sempre e solo il proprietario corrente ({@code ownerKey()}), anche per l'amministratore o chi ha {@code data:all}
     * (per cui {@code restrictedTo()} e' vuoto e vedrebbe i dati di tutti sommati ai suoi).
     */
    private String owner() {
        return scope.ownerKey();
    }
}
