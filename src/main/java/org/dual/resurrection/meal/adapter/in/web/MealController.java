package org.dual.resurrection.meal.adapter.in.web;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealRejectedException;
import org.dual.resurrection.meal.port.in.IMeals;
import org.dual.resurrection.shared.adapter.in.web.Decimals;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;

/**
 * I pasti-scorciatoia: l'elenco con la creazione ({@code /meals}) e il dettaglio con le voci ({@code /meals/{id}}). La composizione di un pasto (una lista di
 * cibi con quantita') non entra in un CRUD generico: e' una pagina propria. Con htmx le modifiche rispondono col solo fragment del dettaglio.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class MealController {

    /** Nel select del cibo, {@code p<id>} e' una porzione con nome; un numero solo e' il cibo a peso. */
    private static final String PORTION_PREFIX = "p";
    private static final BigDecimal PORTIONS_MAX = new BigDecimal("1000");
    private static final String DETAIL_FRAGMENT = "fragments/app/meal-detail :: detail";

    private final IMeals meals;
    private final IFoods foods;
    private final Messages messages;

    public MealController(IMeals meals, IFoods foods, Messages messages) {
        this.meals = meals;
        this.foods = foods;
        this.messages = messages;
    }

    @GetMapping("/meals")
    public String list(Model model) {
        model.addAttribute("meals", meals.list());
        model.addAttribute("error", null);
        return "app/meals";
    }

    @PostMapping("/meals")
    public String create(@RequestParam(defaultValue = "") String name, Model model) {
        try {
            Meal meal = meals.create(name);
            return "redirect:/meals/" + meal.getId();
        } catch (MealRejectedException e) {
            model.addAttribute("meals", meals.list());
            model.addAttribute("error", messages.get(e.messageKey()));
            return "app/meals";
        }
    }

    @GetMapping("/meals/{id}")
    public String detail(@PathVariable long id, Model model) {
        if (!fill(model, id, null)) {
            return "redirect:/meals";
        }
        return "app/meal";
    }

    @PostMapping("/meals/{id}/items")
    public String addItem(@PathVariable long id, @RequestParam(defaultValue = "") String food, @RequestParam(defaultValue = "") String quantity, Model model,
                          @RequestHeader(value = "HX-Request", required = false) String htmx) {
        String error = null;
        try {
            if (food.strip().startsWith(PORTION_PREFIX)) {
                addPortion(id, parseId(food.strip().substring(1)), quantity);
            } else {
                meals.addItem(id, parseId(food), Decimals.parse(quantity));
            }
        } catch (MealRejectedException e) {
            error = messages.get(e.messageKey());
        }
        return respond(id, error, model, htmx);
    }

    /** Una porzione con nome: la quantita' e' il numero di porzioni (vuoto = 1); la voce resta salvata nell'unita' di base del cibo, il calcolo e' del codice. */
    private void addPortion(long mealId, long portionId, String count) {
        FoodPortion portion = foods.findPortion(portionId).orElseThrow(() -> new MealRejectedException("meal.error.foodNotFound"));
        BigDecimal times = count == null || count.isBlank() ? BigDecimal.ONE : Decimals.parse(count);
        if (times == null || times.signum() <= 0 || times.compareTo(PORTIONS_MAX) > 0) {
            throw new MealRejectedException("meal.error.quantity");
        }
        meals.addItem(mealId, portion.getFoodId(), portion.getAmount().multiply(times).setScale(2, RoundingMode.HALF_UP));
    }

    @PostMapping("/meals/{id}/items/{itemId}/delete")
    public String removeItem(@PathVariable long id, @PathVariable long itemId, Model model, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        meals.removeItem(itemId);
        return respond(id, null, model, htmx);
    }

    /** Con htmx un redirect verrebbe seguito e la pagina intera finirebbe dentro il form: si risponde con {@code HX-Redirect}. */
    @PostMapping("/meals/{id}/delete")
    public ResponseEntity<Void> delete(@PathVariable long id, @RequestHeader(value = "HX-Request", required = false) String htmx) {
        meals.delete(id);
        var list = ServletUriComponentsBuilder.fromCurrentContextPath().path("/meals").build();
        if (htmx == null) {
            return ResponseEntity.status(HttpStatus.SEE_OTHER).location(list.toUri()).build();
        }
        return ResponseEntity.ok().header("HX-Redirect", list.getPath()).build();
    }

    private String respond(long id, String error, Model model, String htmx) {
        if (htmx == null) {
            return "redirect:/meals/" + id;
        }
        return fill(model, id, error) ? DETAIL_FRAGMENT : "redirect:/meals";
    }

    private boolean fill(Model model, long id, String error) {
        var detail = meals.detail(id);
        if (detail.isEmpty()) {
            return false;
        }
        Map<String, String> foodOptions = new LinkedHashMap<>();
        Map<Long, Food> byId = new HashMap<>();
        for (Food food : foods.search("", 200)) {
            byId.put(food.getId(), food);
            foodOptions.put(String.valueOf(food.getId()), food.getName() + " (" + food.getUnit().symbol() + ")");
        }
        for (FoodPortion portion : foods.allPortions()) {
            Food food = byId.get(portion.getFoodId());
            if (food != null) {
                foodOptions.put(PORTION_PREFIX + portion.getId(), food.getName() + " — " + portion.getLabel() + " ("
                        + portion.getAmount().stripTrailingZeros().toPlainString() + " " + food.getUnit().symbol() + ")");
            }
        }
        model.addAttribute("detail", detail.get());
        model.addAttribute("foodOptions", foodOptions);
        model.addAttribute("error", error);
        return true;
    }

    private static long parseId(String id) {
        try {
            return Long.parseLong(id.strip());
        } catch (NumberFormatException e) {
            return -1;
        }
    }
}
