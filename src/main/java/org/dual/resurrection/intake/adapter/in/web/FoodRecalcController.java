package org.dual.resurrection.intake.adapter.in.web;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.events.port.in.ISystemEvents;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodEventSource;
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

/**
 * Il ricalcolo dei consumi di un cibo ({@code /foods/{id}/recalculate}): i consumi sono uno snapshot, quindi dopo aver corretto i valori di un cibo le
 * registrazioni passate restano coi vecchi numeri. Qui si sceglie da che giorno in poi riscriverle: prima l'ANTEPRIMA (quanti cambiano, di quanto variano i
 * totali), poi l'applicazione esplicita. Sta nel feature {@code intake} perche' e' lui a possedere i consumi; il cibo lo legge solo da {@code IFoods}.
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
    public String page(@PathVariable long id, @RequestParam(required = false) String from, @RequestParam(required = false) Integer done, Model model) {
        Food food = foods.find(id).orElse(null);
        if (food == null) {
            return "redirect:/foods";
        }
        LocalDate today = intake.today();
        LocalDate fromDate = parse(from);
        String error = null;
        RecalcPreview preview = null;
        if (from != null && !from.isBlank()) {
            if (fromDate == null) {
                error = messages.get("intake.error.recalcDate");
            } else {
                preview = intake.previewRecalculation(id, fromDate);
            }
        }
        model.addAttribute("food", food);
        model.addAttribute("fromIso", (fromDate == null ? today : fromDate).toString());
        model.addAttribute("todayIso", today.toString());
        model.addAttribute("preview", preview);
        model.addAttribute("done", done);
        model.addAttribute("error", error);
        return "app/food-recalc";
    }

    @PostMapping("/foods/{id}/recalculate")
    public String apply(@PathVariable long id, @RequestParam String from) {
        LocalDate fromDate = parse(from);
        try {
            if (fromDate == null) {
                throw new IntakeRejectedException("intake.error.recalcDate");
            }
            RecalcPreview result = intake.recalculate(id, fromDate);
            systemEvents.info(FoodEventSource.TRACKER, "intake.recalculate", "food:" + id,
                    messages.get("intake.recalc.event", result.changed(), fromDate.toString()));
            return "redirect:/foods/" + id + "/recalculate?from=" + fromDate + "&done=" + result.changed();
        } catch (IntakeRejectedException e) {
            return "redirect:/foods/" + id + "/recalculate?from=" + (fromDate == null ? "" : fromDate);
        }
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
