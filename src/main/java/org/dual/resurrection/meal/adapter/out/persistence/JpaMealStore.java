package org.dual.resurrection.meal.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealItem;
import org.dual.resurrection.meal.port.out.IMealStore;
import org.springframework.stereotype.Component;

@Component
class JpaMealStore implements IMealStore {

    private final MealRepository meals;
    private final MealItemRepository items;
    private final IDataScope scope;

    JpaMealStore(MealRepository meals, MealItemRepository items, IDataScope scope) {
        this.meals = meals;
        this.items = items;
        this.scope = scope;
    }

    @Override
    public List<Meal> findAll() {
        return meals.findVisible(owner());
    }

    @Override
    public Optional<Meal> findById(long id) {
        return meals.findVisibleById(id, owner());
    }

    @Override
    public Optional<Meal> findByName(String name) {
        return meals.findVisibleByName(name, owner()).stream().findFirst();
    }

    @Override
    public Meal save(Meal meal) {
        return meals.save(meal);
    }

    @Override
    public void delete(Meal meal) {
        meals.delete(meal);
    }

    @Override
    public List<MealItem> items(long mealId) {
        return items.findByMealIdOrderByPositionAscIdAsc(mealId);
    }

    @Override
    public Optional<MealItem> findItem(long itemId) {
        return items.findById(itemId).filter(i -> meals.findVisibleById(i.getMealId(), owner()).isPresent());
    }

    @Override
    public MealItem saveItem(MealItem item) {
        return items.save(item);
    }

    @Override
    public void deleteItem(MealItem item) {
        items.delete(item);
    }

    @Override
    public void reassignOwner(String from, String to) {
        meals.reassignOwner(from, to);
    }

    /** Le righe dipendenti (porzioni, voci) se ne vanno con la cascata del database. */
    @Override
    public void deleteByOwner(String owner) {
        meals.deleteByOwner(owner);
    }

    /**
     * Il diario e' PERSONALE: si legge sempre e solo il proprietario corrente ({@code ownerKey()}), anche per l'amministratore o chi ha {@code data:all}
     * (per cui {@code restrictedTo()} e' vuoto e vedrebbe i dati di tutti sommati ai suoi).
     */
    private String owner() {
        return scope.ownerKey();
    }
}
