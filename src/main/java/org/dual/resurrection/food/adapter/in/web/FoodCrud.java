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
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.domain.FoodSource;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.springframework.stereotype.Component;

/** L'anagrafica dei cibi come CRUD ({@code /crud/foods}, scheda «Cibi» di {@code FoodListPage}). Valori per 100 g/ml. */
@Component
class FoodCrud implements ICrudDefinition<FoodForm> {

    static final String ID = "foods";
    private static final int ALL = 10_000;

    private static final List<CrudOption> UNITS = List.of(new CrudOption("G", "food.unit.G"), new CrudOption("ML", "food.unit.ML"));

    private final IFoods foods;
    private final Messages messages;

    FoodCrud(IFoods foods, Messages messages) {
        this.foods = foods;
        this.messages = messages;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String titleKey() {
        return "food.title";
    }

    @Override
    public String itemKey() {
        return "food.item";
    }

    @Override
    public String deleteConfirmKey() {
        return "food.confirm.delete";
    }

    @Override
    public Class<FoodForm> beanType() {
        return FoodForm.class;
    }

    @Override
    public String viewPermission() {
        return "tracker:use";
    }

    @Override
    public List<String> columnKeys() {
        return List.of("food.column.name", "food.column.unit", "food.column.kcal", "food.column.protein", "food.column.carbs", "food.column.fat",
                "food.column.satFat", "food.column.fiber");
    }

    @Override
    public List<CrudField> fields() {
        return List.of(
                CrudField.of("name", CrudFieldType.TEXT, "food.column.name"),
                CrudField.of("unit", CrudFieldType.SELECT, "food.column.unit", UNITS).withHelp("food.help.unit"),
                CrudField.of("kcal100", CrudFieldType.NUMBER, "food.field.kcal").withStep("0.1").withHelp("food.help.per100"),
                CrudField.of("protein100", CrudFieldType.NUMBER, "food.field.protein").withStep("0.1"),
                CrudField.of("carbs100", CrudFieldType.NUMBER, "food.field.carbs").withStep("0.1"),
                CrudField.of("fat100", CrudFieldType.NUMBER, "food.field.fat").withStep("0.1"),
                CrudField.of("satFat100", CrudFieldType.NUMBER, "food.field.satFat").withStep("0.1").withHelp("food.help.satFat"),
                CrudField.of("fiber100", CrudFieldType.NUMBER, "food.field.fiber").withStep("0.1").withHelp("food.help.fiber"),
                CrudField.of("sourceUrl", CrudFieldType.TEXT, "food.field.sourceUrl"),
                CrudField.of("logByWeight", CrudFieldType.SWITCH, "food.field.logByWeight").withHelp("food.help.logByWeight"));
    }

    @Override
    public FoodForm newInstance() {
        return new FoodForm();
    }

    @Override
    public String idOf(FoodForm bean) {
        return bean.getId() == null ? "" : bean.getId();
    }

    @Override
    public List<String> cells(FoodForm bean) {
        return List.of(bean.getName(), messages.get("food.unit." + bean.getUnit()), num(bean.getKcal100()), num(bean.getProtein100()), num(bean.getCarbs100()),
                num(bean.getFat100()), num(bean.getSatFat100()), num(bean.getFiber100()));
    }

    /** Filtri a chip: unita' di misura e «registrabile a peso». */
    @Override
    public List<CrudFilter> filters() {
        return List.of(
                CrudFilter.text("q", "food.filter.name"),
                new CrudFilter("unit", "food.filter.unit", UNITS),
                new CrudFilter("byWeight", "food.filter.byWeight", List.of(new CrudOption("yes", "food.filter.yes"), new CrudOption("no", "food.filter.no"))));
    }

    /** Filtra e ordina qui, sui VALORI (le colonne numeriche per numero, non per testo): i cibi di una persona sono poche centinaia. */
    @Override
    public boolean sortableInStore() {
        return true;
    }

    @Override
    public Paged<FoodForm> page(CrudQuery query) {
        String unit = query.filter("unit");
        String byWeight = query.filter("byWeight");
        List<FoodForm> rows = new ArrayList<>();
        // la ricerca per nome e' quella tollerante dell'anagrafica (senza accenti ne' maiuscole, anche con un refuso), per rilevanza
        for (Food food : foods.search(query.filter("q") == null ? "" : query.filter("q"), ALL)) {
            if ((unit == null || food.getUnit().name().equals(unit))
                    && (byWeight == null || food.isLogByWeight() == "yes".equals(byWeight))) {
                rows.add(toForm(food));
            }
        }
        CrudSort sort = query.sort();
        if (sort != null) {
            Comparator<FoodForm> by = comparator(sort.column());
            if (by != null) {
                rows.sort(sort.descending() ? by.reversed() : by);
            }
        }
        return Paged.ofList(rows, query.pageIndex(), query.pageSize());
    }

    /** Il confronto della colonna {@code column} (indice di {@code columnKeys()}); {@code null} = colonna sconosciuta, nessun ordine. Le vuote in fondo. */
    private static Comparator<FoodForm> comparator(int column) {
        Comparator<java.math.BigDecimal> numbers = Comparator.nullsLast(Comparator.naturalOrder());
        return switch (column) {
            case 0 -> Comparator.comparing(FoodForm::getName, String.CASE_INSENSITIVE_ORDER);
            case 1 -> Comparator.comparing(FoodForm::getUnit);
            case 2 -> Comparator.comparing(FoodForm::getKcal100, numbers);
            case 3 -> Comparator.comparing(FoodForm::getProtein100, numbers);
            case 4 -> Comparator.comparing(FoodForm::getCarbs100, numbers);
            case 5 -> Comparator.comparing(FoodForm::getFat100, numbers);
            case 6 -> Comparator.comparing(FoodForm::getSatFat100, numbers);
            case 7 -> Comparator.comparing(FoodForm::getFiber100, numbers);
            default -> null;
        };
    }

    @Override
    public Optional<FoodForm> find(String id) {
        return parse(id).flatMap(foods::find).map(FoodCrud::toForm);
    }

    @Override
    public FoodForm save(FoodForm bean, CrudOperation operation) {
        Long id = operation == CrudOperation.CREATE ? null : parse(bean.getId()).orElseThrow(() -> new CrudException(messages.get("food.error.notFound")));
        Optional<Food> existing = id == null ? Optional.empty() : foods.find(id);
        FoodSource source = existing.map(Food::getSource).orElse(FoodSource.MANUAL);
        String url = bean.getSourceUrl() == null || bean.getSourceUrl().isBlank() ? null : bean.getSourceUrl().strip();
        Nutrients per100 = new Nutrients(bean.getKcal100(), bean.getProtein100(), bean.getCarbs100(), bean.getFat100(), bean.getSatFat100(), bean.getFiber100());
        return toForm(foods.save(new FoodDraft(id, bean.getName(), FoodUnit.valueOf(bean.getUnit()), per100, source, url, bean.isLogByWeight())));
    }

    @Override
    public void delete(String id) {
        parse(id).ifPresent(foods::delete);
    }

    /** Un rifiuto atteso (valori incoerenti, nome doppio, cibo usato da un pasto) torna nel form o sopra la lista come messaggio. */
    @Override
    public Optional<String> rejection(RuntimeException e) {
        return e instanceof FoodRejectedException rejected ? Optional.of(messages.get(rejected.messageKey())) : Optional.empty();
    }

    private static FoodForm toForm(Food food) {
        FoodForm form = new FoodForm();
        form.setId(String.valueOf(food.getId()));
        form.setName(food.getName());
        form.setUnit(food.getUnit().name());
        Nutrients n = food.per100();
        form.setKcal100(n.kcal());
        form.setProtein100(n.protein());
        form.setCarbs100(n.carbs());
        form.setFat100(n.fat());
        form.setSatFat100(n.satFat());
        form.setFiber100(n.fiber());
        form.setSourceUrl(food.getSourceUrl());
        form.setLogByWeight(food.isLogByWeight());
        return form;
    }

    private static Optional<Long> parse(String id) {
        try {
            return id == null || id.isBlank() ? Optional.empty() : Optional.of(Long.valueOf(id));
        } catch (NumberFormatException e) {
            return Optional.empty();
        }
    }

    private static String num(java.math.BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
