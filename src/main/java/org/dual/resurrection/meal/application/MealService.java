package org.dual.resurrection.meal.application;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import com.trenolab.hexa.core.kernel.Paged;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealDetail;
import org.dual.resurrection.meal.domain.MealItem;
import org.dual.resurrection.meal.domain.MealLine;
import org.dual.resurrection.meal.domain.MealRejectedException;
import org.dual.resurrection.meal.domain.MealSummary;
import org.dual.resurrection.meal.port.in.IMeals;
import org.dual.resurrection.meal.port.out.IMealStore;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class MealService implements IMeals {

    private static final int NAME_MAX = 120;

    private final IMealStore store;
    private final IFoods foods;
    private final IDataScope scope;

    public MealService(IMealStore store, IFoods foods, IDataScope scope) {
        this.store = store;
        this.foods = foods;
        this.scope = scope;
    }

    @Override
    @Transactional(readOnly = true)
    public List<MealSummary> list() {
        List<MealSummary> out = new ArrayList<>();
        for (Meal meal : store.findAll()) {
            MealDetail detail = build(meal);
            out.add(new MealSummary(meal, detail.lines().size(), detail.total()));
        }
        return out;
    }

    /** I pasti di una persona sono poche decine: si filtra qui sul nome e si costruiscono i totali solo per la pagina richiesta. */
    @Override
    @Transactional(readOnly = true)
    public Paged<MealSummary> search(String query, int pageIndex, int pageSize) {
        String needle = fold(query);
        List<Meal> matching = store.findAll().stream().filter(m -> needle.isEmpty() || fold(m.getName()).contains(needle)).toList();
        return Paged.ofList(matching, pageIndex, pageSize).map(meal -> {
            MealDetail detail = build(meal);
            return new MealSummary(meal, detail.lines().size(), detail.total());
        });
    }

    private static String fold(String text) {
        return text == null ? "" : Normalizer.normalize(text.strip(), Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<Meal> find(long id) {
        return store.findById(id);
    }

    @Override
    @Transactional(readOnly = true)
    public Optional<MealDetail> detail(long id) {
        return store.findById(id).map(this::build);
    }

    @Override
    @Transactional
    public Meal create(String name) {
        String trimmed = checkedName(name, null);
        return store.save(new Meal(scope.ownerKey(), trimmed));
    }

    @Override
    @Transactional
    public void rename(long id, String name) {
        Meal meal = store.findById(id).orElseThrow(() -> new MealRejectedException("meal.error.notFound"));
        meal.rename(checkedName(name, id));
        store.save(meal);
    }

    @Override
    @Transactional
    public void delete(long id) {
        store.findById(id).ifPresent(store::delete);
    }

    @Override
    @Transactional
    public void addItem(long mealId, long foodId, BigDecimal quantity) {
        Meal meal = store.findById(mealId).orElseThrow(() -> new MealRejectedException("meal.error.notFound"));
        Food food = foods.find(foodId).orElseThrow(() -> new MealRejectedException("meal.error.foodNotFound"));
        if (quantity == null || quantity.signum() <= 0) {
            throw new MealRejectedException("meal.error.quantity");
        }
        int position = store.items(meal.getId()).stream().mapToInt(MealItem::getPosition).max().orElse(-1) + 1;
        store.saveItem(new MealItem(meal.getId(), food.getId(), quantity, position));
    }

    @Override
    @Transactional
    public void removeItem(long itemId) {
        store.findItem(itemId).ifPresent(store::deleteItem);
    }

    private MealDetail build(Meal meal) {
        List<MealLine> lines = new ArrayList<>();
        Nutrients total = Nutrients.ZERO;
        for (MealItem item : store.items(meal.getId())) {
            // Il cibo e' della stessa persona del pasto: se non si vede (dati incoerenti) la voce e' saltata, mai un guasto della pagina.
            Optional<Food> food = foods.find(item.getFoodId());
            if (food.isEmpty()) {
                continue;
            }
            Nutrients nutrients = food.get().forQuantity(item.getQuantity());
            lines.add(new MealLine(item, food.get(), nutrients));
            total = total.plus(nutrients);
        }
        return new MealDetail(meal, lines, total);
    }

    private String checkedName(String name, Long ownId) {
        String trimmed = name == null ? "" : name.strip();
        if (trimmed.isEmpty()) {
            throw new MealRejectedException("meal.error.nameRequired");
        }
        if (trimmed.length() > NAME_MAX) {
            throw new MealRejectedException("meal.error.nameTooLong");
        }
        if (store.findByName(trimmed).filter(m -> !m.getId().equals(ownId)).isPresent()) {
            throw new MealRejectedException("meal.error.duplicate");
        }
        return trimmed;
    }
}
