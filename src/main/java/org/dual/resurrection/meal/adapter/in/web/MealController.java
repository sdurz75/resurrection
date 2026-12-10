package org.dual.resurrection.meal.adapter.in.web;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.math.RoundingMode;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.trenolab.hexa.core.kernel.Paged;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import com.trenolab.hexa.core.web.PaginationSupport;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealRejectedException;
import org.dual.resurrection.meal.domain.MealSummary;
import org.dual.resurrection.meal.port.in.IMeals;
import org.dual.resurrection.shared.adapter.in.web.Decimals;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.support.ServletUriComponentsBuilder;
import org.springframework.web.util.UriUtils;

/**
 * I pasti-scorciatoia: l'elenco con ricerca per nome e paginazione, e la creazione in una dialog ({@code /meals}), e il dettaglio con le voci ({@code /meals/{id}}).
 * La composizione di un pasto (una lista di cibi con quantita') non entra in un CRUD generico, che non sa collegare una riga a una pagina di dettaglio: l'elenco
 * e' una pagina propria, con gli stessi componenti del kit. Con htmx le modifiche rispondono col solo fragment del dettaglio.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class MealController {

    /** Nel select del cibo, {@code p<id>} e' una porzione con nome; un numero solo e' il cibo a peso. */
    private static final String PORTION_PREFIX = "p";
    private static final BigDecimal PORTIONS_MAX = new BigDecimal("1000");
    private static final String RESULTS = "meals-results";
    private static final int PAGE_SIZE = 12;
    private static final String DETAIL_FRAGMENT = "fragments/app/meal-detail :: detail";

    private final IMeals meals;
    private final IFoods foods;
    private final Messages messages;

    public MealController(IMeals meals, IFoods foods, Messages messages) {
        this.meals = meals;
        this.foods = foods;
        this.messages = messages;
    }

    /** Il filtro e la paginazione rispondono (HX-Target {@code meals-results}) col solo fragment dei risultati; l'indirizzo segue la ricerca. */
    @GetMapping("/meals")
    public String list(@RequestParam(name = "q", defaultValue = "") String q, @RequestParam(name = "page", defaultValue = "1") int page, Model model,
                       @RequestHeader(value = "HX-Target", required = false) String htmxTarget, HttpServletRequest request, HttpServletResponse response) {
        int currentPage = fill(model, q, page);
        model.addAttribute("name", "");
        model.addAttribute("error", null);
        if (RESULTS.equals(htmxTarget)) {
            response.setHeader("HX-Replace-Url", request.getContextPath() + "/meals?q=" + encode(q.strip()) + (currentPage > 1 ? "&page=" + currentPage : ""));
            return "app/meals :: results";
        }
        return "app/meals";
    }

    /** Elimina dall'elenco (il cestino di una riga, dopo la conferma) e ridisegna i risultati con la stessa ricerca e pagina: se la pagina si svuota si ripiega sull'ultima. */
    @DeleteMapping("/meals/{id}")
    public String deleteFromList(@PathVariable long id, @RequestParam(name = "q", defaultValue = "") String q, @RequestParam(name = "page", defaultValue = "1") int page,
                                 Model model, HttpServletRequest request, HttpServletResponse response) {
        meals.delete(id);
        int currentPage = fill(model, q, page);
        model.addAttribute("name", "");
        model.addAttribute("error", null);
        response.setHeader("HX-Replace-Url", request.getContextPath() + "/meals?q=" + encode(q.strip()) + (currentPage > 1 ? "&page=" + currentPage : ""));
        return "app/meals :: results";
    }

    /** Un rifiuto atteso (nome vuoto o doppio) riapre la dialog con il messaggio e il nome digitato; il nome buono porta al dettaglio, dove si aggiungono i cibi. */
    @PostMapping("/meals")
    public String create(@RequestParam(defaultValue = "") String name, Model model) {
        try {
            Meal meal = meals.create(name);
            return "redirect:/meals/" + meal.getId();
        } catch (MealRejectedException e) {
            fill(model, "", 1);
            model.addAttribute("name", name);
            model.addAttribute("error", messages.get(e.messageKey()));
            return "app/meals";
        }
    }

    /** Riempie il model dell'elenco e restituisce la pagina effettiva (una pagina oltre l'ultima, dopo una ricerca piu' stretta, ripiega sull'ultima). */
    private int fill(Model model, String q, int requestedPage) {
        String query = q.strip();
        Paged<MealSummary> found = meals.search(query, Math.max(1, requestedPage) - 1, PAGE_SIZE);
        if (found.isEmpty() && found.totalElements() > 0) {
            found = meals.search(query, found.totalPages() - 1, PAGE_SIZE);
        }
        int currentPage = found.pageIndex() + 1;
        model.addAttribute("meals", found.content());
        model.addAttribute("q", query);
        model.addAttribute("basePath", "/meals" + (query.isEmpty() ? "" : "?q=" + encode(query)));
        model.addAttribute("currentPage", currentPage);
        model.addAttribute("totalPages", found.totalPages());
        model.addAttribute("hasPrevious", found.hasPrevious());
        model.addAttribute("hasNext", found.hasNext());
        model.addAttribute("pageNumbers", PaginationSupport.window(currentPage, found.totalPages()));
        model.addAttribute("totalElements", found.totalElements());
        model.addAttribute("pageSize", found.pageSize());
        return currentPage;
    }

    private static String encode(String text) {
        return UriUtils.encodeQueryParam(text, StandardCharsets.UTF_8);
    }

    @GetMapping("/meals/{id}")
    public String detail(@PathVariable long id, Model model) {
        return detailPage(model, id, null, null);
    }

    /** Un rifiuto atteso (nome vuoto, lungo o gia' di un altro pasto) riapre la dialog col messaggio e il nome digitato; il nome buono torna alla pagina del pasto. */
    @PostMapping("/meals/{id}/rename")
    public String rename(@PathVariable long id, @RequestParam(defaultValue = "") String name, Model model) {
        try {
            meals.rename(id, name);
            return "redirect:/meals/" + id;
        } catch (MealRejectedException e) {
            return detailPage(model, id, name, messages.get(e.messageKey()));
        }
    }

    /** La pagina del pasto; {@code renameError} non nullo = la dialog «Rinomina» si apre da sola, con {@code name} nel campo. */
    private String detailPage(Model model, long id, String name, String renameError) {
        if (!fill(model, id, null)) {
            return "redirect:/meals";
        }
        model.addAttribute("name", name != null ? name : meals.find(id).map(Meal::getName).orElse(""));
        model.addAttribute("renameError", renameError);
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
