package org.dual.resurrection.food.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import com.trenolab.hexa.core.kernel.Paged;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.port.out.IFoodStore;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Component;

@Component
class JpaFoodStore implements IFoodStore {

    private final FoodRepository foods;
    private final FoodPortionRepository portions;
    private final IDataScope scope;

    JpaFoodStore(FoodRepository foods, FoodPortionRepository portions, IDataScope scope) {
        this.foods = foods;
        this.portions = portions;
        this.scope = scope;
    }

    @Override
    public List<Food> search(String text, int limit) {
        String wanted = text == null ? "" : text.strip();
        return wanted.isEmpty() ? foods.search(owner(), pattern(""), PageRequest.of(0, limit)).getContent() : foods.searchTolerant(owner(), wanted, limit);
    }

    @Override
    public Paged<Food> page(String text, int pageIndex, int pageSize) {
        Page<Food> page = foods.search(owner(), pattern(text), PageRequest.of(pageIndex, pageSize));
        return new Paged<>(page.getContent(), pageIndex, pageSize, page.getTotalElements());
    }

    @Override
    public Optional<Food> findById(long id) {
        return foods.findVisible(id, owner());
    }

    @Override
    public Optional<Food> findByName(String name) {
        return foods.findByNameVisible(name, owner()).stream().findFirst();
    }

    @Override
    public Food save(Food food) {
        return foods.save(food);
    }

    @Override
    public void delete(Food food) {
        try {
            foods.delete(food);
            foods.flush();
        } catch (DataIntegrityViolationException e) {
            // La FK di rs_meal_item e' senza cascata: un pasto che usa il cibo lo trattiene. Esito atteso, un messaggio all'utente.
            throw new FoodRejectedException("food.error.inUse");
        }
    }

    @Override
    public List<FoodPortion> portions(long foodId) {
        return portions.findByFoodIdOrderByAmountAscIdAsc(foodId);
    }

    @Override
    public List<FoodPortion> allPortions() {
        return portions.findAllVisible(owner());
    }

    @Override
    public Optional<FoodPortion> findPortion(long portionId) {
        return portions.findById(portionId).filter(p -> foods.findVisible(p.getFoodId(), owner()).isPresent());
    }

    @Override
    public FoodPortion savePortion(FoodPortion portion) {
        return portions.save(portion);
    }

    @Override
    public void deletePortion(FoodPortion portion) {
        portions.delete(portion);
    }

    /**
     * Il diario e' PERSONALE: si legge sempre e solo il proprietario corrente ({@code ownerKey()}), anche per l'amministratore o chi ha {@code data:all}
     * (per cui {@code restrictedTo()} e' vuoto e vedrebbe i dati di tutti sommati ai suoi).
     */
    @Override
    public void reassignOwner(String from, String to) {
        foods.reassignOwner(from, to);
    }

    /** Le righe dipendenti (porzioni, voci) se ne vanno con la cascata del database. */
    @Override
    public void deleteByOwner(String owner) {
        foods.deleteByOwner(owner);
    }

    private String owner() {
        return scope.ownerKey();
    }

    /** Il pattern LIKE per «contiene», in minuscolo, con {@code % _ \} del testo cercato resi letterali. */
    private static String pattern(String text) {
        String t = text == null ? "" : text.strip().toLowerCase();
        return "%" + t.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_") + "%";
    }
}
