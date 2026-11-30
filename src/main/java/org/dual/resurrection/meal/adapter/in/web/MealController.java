package org.dual.resurrection.meal.adapter.in.web;

import java.util.LinkedHashMap;
import java.util.Map;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Food;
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
            meals.addItem(id, parseId(food), Decimals.parse(quantity));
        } catch (MealRejectedException e) {
            error = messages.get(e.messageKey());
        }
        return respond(id, error, model, htmx);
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
        for (Food food : foods.search("", 200)) {
            foodOptions.put(String.valueOf(food.getId()), food.getName() + " (" + food.getUnit().symbol() + ")");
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
