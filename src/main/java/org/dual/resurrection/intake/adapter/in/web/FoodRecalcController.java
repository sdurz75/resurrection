package org.dual.resurrection.intake.adapter.in.web;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodEventSource;
import org.dual.resurrection.food.domain.FoodRejectedException;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.food.port.in.IFoods;
import org.dual.resurrection.intake.domain.IntakeRejectedException;
import org.dual.resurrection.intake.domain.RecalcPreview;
import org.dual.resurrection.intake.port.in.IIntakeLog;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.util.UriComponentsBuilder;

/**
 * Il ricalcolo dei consumi di un cibo ({@code /foods/{id}/recalculate}): i consumi sono uno snapshot, quindi dopo aver corretto i valori di un cibo le
 * registrazioni passate restano coi vecchi numeri. Qui si sceglie il periodo (dal giorno, al giorno; senza fine = fino a oggi) in cui riscriverle: prima l'ANTEPRIMA (quanti cambiano, di quanto variano i
 * totali), poi l'applicazione esplicita. Si arriva qui dal salvataggio dei valori nella scheda del cibo ({@code POST /foods/{id}/values}), se si indica un giorno. Sta nel feature {@code intake} perche' e' lui a possedere i consumi; il cibo lo legge solo da {@code IFoods}.
 */
@Controller
@RequiresPermission(permission = "tracker:use")
public class FoodRecalcController {

    private final IIntakeLog intake;
    private final IFoods foods;
    private final ISystemEvents systemEvents;
    private final Messages messages;

    public FoodRecalcController(IIntakeLog intake, IFoods foods, ISystemEvents systemEvents, Messages messages) {
        this.intake = intake;
        this.foods = foods;
        this.systemEvents = systemEvents;
        this.messages = messages;
    }

    /** Senza {@code from} mostra solo la scelta del giorno (preimpostato a oggi); con {@code from} calcola l'anteprima. {@code done} e' l'esito di un'applicazione appena fatta. */
    @GetMapping("/foods/{id}/recalculate")
    public String page(@PathVariable long id, @RequestParam(required = false) String from, @RequestParam(required = false) String to,
                       @RequestParam(required = false) Integer done, Model model) {
        Food food = foods.find(id).orElse(null);
        if (food == null) {
            return "redirect:/foods";
        }
        LocalDate today = intake.today();
        LocalDate fromDate = parse(from);
        LocalDate toDate = to == null || to.isBlank() ? today : parse(to);
        String error = null;
        RecalcPreview preview = null;
        if (from != null && !from.isBlank()) {
            if (fromDate == null || toDate == null) {
                error = messages.get("intake.error.recalcDate");
            } else if (toDate.isBefore(fromDate)) {
                error = messages.get("intake.error.recalcPeriod");
            } else {
                preview = intake.previewRecalculation(id, fromDate, toDate);
            }
        }
        model.addAttribute("food", food);
        model.addAttribute("fromIso", (fromDate == null ? today : fromDate).toString());
        model.addAttribute("toIso", (toDate == null ? today : toDate).toString());
        model.addAttribute("todayIso", today.toString());
        model.addAttribute("preview", preview);
        model.addAttribute("done", done);
        model.addAttribute("error", error);
        return "app/food-recalc";
    }

    @PostMapping("/foods/{id}/recalculate")
    public String apply(@PathVariable long id, @RequestParam String from, @RequestParam(defaultValue = "") String to) {
        LocalDate fromDate = parse(from);
        LocalDate toDate = to.isBlank() ? intake.today() : parse(to);
        try {
            RecalcPreview result = intake.recalculate(id, fromDate, toDate);
            systemEvents.info(FoodEventSource.TRACKER, "intake.recalculate", "food:" + id,
                    messages.get("intake.recalc.event", result.changed(), fromDate.toString(), toDate.toString()));
            return "redirect:/foods/" + id + "/recalculate?from=" + fromDate + "&to=" + toDate + "&done=" + result.changed();
        } catch (IntakeRejectedException e) {
            return "redirect:/foods/" + id + "/recalculate?from=" + (fromDate == null ? "" : fromDate) + (toDate == null || fromDate == null ? "" : "&to=" + toDate);
        }
    }

    /**
     * Salva i valori per 100 dalla scheda del cibo (nome, unita', fonte e foto non cambiano). Con un periodo indicato (dal giorno, al giorno facoltativo) rimanda all'anteprima del ricalcolo, altrimenti torna alla scheda.
     * Un valore illeggibile o incoerente riapre la scheda con il messaggio.
     */
    @PostMapping("/foods/{id}/values")
    public String saveValues(@PathVariable long id, @RequestParam(defaultValue = "") String kcal, @RequestParam(defaultValue = "") String protein,
                             @RequestParam(defaultValue = "") String carbs, @RequestParam(defaultValue = "") String fat, @RequestParam(defaultValue = "") String satFat,
                             @RequestParam(defaultValue = "") String fiber, @RequestParam(defaultValue = "") String from, @RequestParam(defaultValue = "") String to, Model model) {
        Food food = foods.find(id).orElse(null);
        if (food == null) {
            return "redirect:/foods";
        }
        try {
            BigDecimal k = number(kcal);
            BigDecimal p = number(protein);
            BigDecimal c = number(carbs);
            BigDecimal f = number(fat);
            BigDecimal s = number(satFat);
            if (k == null || p == null || c == null || f == null || s == null) {
                throw new FoodRejectedException("food.error.valuesRequired");
            }
            foods.save(new FoodDraft(id, food.getName(), food.getUnit(), new Nutrients(k, p, c, f, s, number(fiber)), food.getSource(), food.getSourceUrl(), food.isLogByWeight()));
        } catch (FoodRejectedException | NumberFormatException e) {
            model.addAttribute("food", food);
            model.addAttribute("error", messages.get(e instanceof FoodRejectedException rejected ? rejected.messageKey() : "food.error.valuesRequired"));
            return "app/food";
        }
        if (from.isBlank()) {
            return "redirect:/foods/" + id + "?saved=1";
        }
        return "redirect:" + UriComponentsBuilder.fromPath("/foods/{id}/recalculate").queryParam("from", from.strip()).queryParamIfPresent("to", to.isBlank() ? java.util.Optional.empty() : java.util.Optional.of(to.strip())).buildAndExpand(id).encode().toUriString();
    }

    /** Un numero con punto o virgola decimale; vuoto = {@code null}. */
    private static BigDecimal number(String text) {
        return text == null || text.isBlank() ? null : new BigDecimal(text.strip().replace(',', '.'));
    }

    /** Una data valida e non futura, o {@code null}. */
    private LocalDate parse(String from) {
        if (from == null || from.isBlank()) {
            return null;
        }
        try {
            LocalDate parsed = LocalDate.parse(from.strip());
            return parsed.isAfter(intake.today()) ? null : parsed;
        } catch (DateTimeParseException e) {
            return null;
        }
    }
}
