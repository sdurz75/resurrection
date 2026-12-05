package org.dual.resurrection.intake.adapter.out.persistence;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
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
    public List<Intake> findBetween(Instant from, Instant to) {
        return repository.findBetween(from, to, owner());
    }

    @Override
    public Optional<Intake> findById(long id) {
        return repository.findVisibleById(id, owner());
    }

    @Override
    public List<Intake> findByFoodBetween(long foodId, Instant from, Instant to) {
        return repository.findByFoodBetween(foodId, from, to, owner());
    }

    @Override
    public void delete(Intake intake) {
        repository.delete(intake);
    }

    @Override
    public List<DayTotals> totalsByDay(Instant from, Instant to, ZoneId zone) {
        return repository.totalsByDay(owner(), from, to, zone.getId()).stream()
                .map(r -> new DayTotals(LocalDate.parse((String) r[0]), new Nutrients(number(r[1]), number(r[2]), number(r[3]), number(r[4]), number(r[5]),
                        r[6] == null ? null : number(r[6])), ((Number) r[7]).intValue())).toList();
    }

    private static BigDecimal number(Object value) {
        return value instanceof BigDecimal d ? d : new BigDecimal(value.toString());
    }

    @Override
    public List<FoodShare> topFoods(Instant from, Instant to, int limit) {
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
    public List<LocalDate> loggedDaysSince(Instant from, ZoneId zone) {
        return repository.loggedDaysSince(owner(), from, zone.getId()).stream().map(LocalDate::parse).toList();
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
