package org.dual.resurrection.food.adapter.in.web;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.crud.domain.CrudException;
import com.trenolab.hexa.core.crud.domain.CrudField;
import com.trenolab.hexa.core.crud.domain.CrudFieldType;
import com.trenolab.hexa.core.crud.domain.CrudFilter;
import com.trenolab.hexa.core.crud.domain.CrudOperation;
import com.trenolab.hexa.core.crud.domain.CrudOption;
import com.trenolab.hexa.core.crud.domain.CrudQuery;
import com.trenolab.hexa.core.crud.domain.CrudSort;
import com.trenolab.hexa.core.crud.port.in.ICrudDefinition;
import com.trenolab.hexa.core.kernel.Paged;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.port.in.IFoods;
import org.springframework.stereotype.Component;

/** Le porzioni con nome dei cibi come CRUD ({@code /crud/food-portions}): «1 fetta = 30 g». */
@Component
class FoodPortionCrud implements ICrudDefinition<FoodPortionForm> {

    static final String ID = "food-portions";

    private final IFoods foods;
    private final Messages messages;

    FoodPortionCrud(IFoods foods, Messages messages) {
        this.foods = foods;
        this.messages = messages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String titleKey() {
        return "food.portion.title";
    }

    @Override
    public String itemKey() {
        return "food.portion.item";
    }

    @Override
    public Class<FoodPortionForm> beanType() {
        return FoodPortionForm.class;
    }

    @Override
    public String viewPermission() {
        return "tracker:use";
    }

    @Override
    public List<String> columnKeys() {
        return List.of("food.portion.column.food", "food.portion.column.label", "food.portion.column.amount");
    }

    /** Il cibo si sceglie anche in modifica (sposta la porzione su un altro cibo); le opzioni sono i cibi della persona (la select ha la ricerca per testo). */
    @Override
    public List<CrudField> fields() {
        List<CrudOption> options = new ArrayList<>();
        for (Food food : foods.search("", 200)) {
            options.add(CrudOption.text(String.valueOf(food.getId()), food.getName()));
        }
        return List.of(
                new CrudField("foodId", CrudFieldType.SELECT, "food.portion.column.food", false, options).withSearch(),
                CrudField.of("label", CrudFieldType.TEXT, "food.portion.column.label"),
                CrudField.of("amount", CrudFieldType.NUMBER, "food.portion.field.amount").withStep("0.1").withHelp("food.portion.help.amount"));
    }

    @Override
    public FoodPortionForm newInstance() {
        return new FoodPortionForm();
    }

    @Override
    public String idOf(FoodPortionForm bean) {
        return bean.getId() == null ? "" : bean.getId();
    }

    @Override
    public List<String> cells(FoodPortionForm bean) {
        return List.of(bean.getFoodName() == null ? "" : bean.getFoodName(), bean.getLabel(),
                bean.getAmount() == null ? "" : bean.getAmount().stripTrailingZeros().toPlainString());
    }

    /** Solo la ricerca di testo (tollerante) per cibo o porzione. */
    @Override
    public List<CrudFilter> filters() {
        return List.of(CrudFilter.text("q", "food.portion.filter.name"));
    }

    /** Filtra e ordina qui, sui valori (la quantita' per numero): le porzioni di una persona sono poche centinaia. */
    @Override
    public boolean sortableInStore() {
        return true;
    }

    @Override
    public Paged<FoodPortionForm> page(CrudQuery query) {
        // il testo cerca fra i cibi (ricerca tollerante dell'anagrafica) e fra le etichette delle porzioni; i cibi trovati vengono prima
        String text = query.filter("q");
        List<Long> matched = text == null ? List.of() : foods.search(text, 10_000).stream().map(Food::getId).toList();
        List<FoodPortionForm> rows = new ArrayList<>(foods.allPortions().stream()
                .filter(portion -> text == null || matched.contains(portion.getFoodId()) || portion.getLabel().toLowerCase().contains(text.toLowerCase()))
                .map(this::toForm).toList());
        if (text != null) {
            rows.sort(Comparator.comparingInt((FoodPortionForm form) -> {
                int at = matched.indexOf(Long.valueOf(form.getFoodId()));
                return at < 0 ? Integer.MAX_VALUE : at;
            }));
        }
        CrudSort sort = query.sort();
        if (sort != null) {
            Comparator<FoodPortionForm> by = switch (sort.column()) {
                case 0 -> Comparator.comparing(FoodPortionForm::getFoodName, String.CASE_INSENSITIVE_ORDER);
                case 1 -> Comparator.comparing(FoodPortionForm::getLabel, String.CASE_INSENSITIVE_ORDER);
                case 2 -> Comparator.comparing(FoodPortionForm::getAmount, Comparator.nullsLast(Comparator.naturalOrder()));
                default -> null;
            };
            if (by != null) {
                rows.sort(sort.descending() ? by.reversed() : by);
            }
        }
        return Paged.ofList(rows, query.pageIndex(), query.pageSize());
    }

    @Override
    public Optional<FoodPortionForm> find(String id) {
        return parse(id).flatMap(foods::findPortion).map(this::toForm);
    }

    @Override
    public FoodPortionForm save(FoodPortionForm bean, CrudOperation operation) {
        Long id = operation == CrudOperation.CREATE ? null : parse(bean.getId()).orElseThrow(() -> new CrudException(messages.get("food.error.notFound")));
        Long foodId = parse(bean.getFoodId()).orElseThrow(() -> new CrudException(messages.get("food.error.notFound")));
        return toForm(foods.savePortion(id, foodId, bean.getLabel(), bean.getAmount()));
    }

    @Override
    public void delete(String id) {
        parse(id).ifPresent(foods::deletePortion);
    }

    @Override
    public Optional<String> rejection(RuntimeException e) {
        return e instanceof FoodRejectedException rejected ? Optional.of(messages.get(rejected.messageKey())) : Optional.empty();
    }

    private FoodPortionForm toForm(FoodPortion portion) {
        FoodPortionForm form = new FoodPortionForm();
        form.setId(String.valueOf(portion.getId()));
        form.setFoodId(String.valueOf(portion.getFoodId()));
        form.setFoodName(foods.find(portion.getFoodId()).map(Food::getName).orElse(""));
        form.setLabel(portion.getLabel());
        form.setAmount(portion.getAmount());
        return form;
    }

    private static Optional<Long> parse(String id) {
        try {
            return id == null || id.isBlank() ? Optional.empty() : Optional.of(Long.valueOf(id));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }
}
