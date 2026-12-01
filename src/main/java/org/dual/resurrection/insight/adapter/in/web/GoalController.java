package org.dual.resurrection.insight.adapter.in.web;

import java.math.BigDecimal;
import com.trenolab.hexa.core.authz.port.in.RequiresPermission;
import com.trenolab.hexa.core.kernel.i18n.Messages;
import org.dual.resurrection.goal.domain.GoalRejectedException;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.goal.port.in.IGoals;
import org.dual.resurrection.shared.adapter.in.web.Decimals;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

/** Gli obiettivi giornalieri personali ({@code /goals}): ogni campo e' facoltativo, vuoto = nessun obiettivo per quel nutriente. */
@Controller
@RequiresPermission(permission = "tracker:use")
public class GoalController {

    private final IGoals goals;
    private final Messages messages;

    public GoalController(IGoals goals, Messages messages) {
        this.goals = goals;
        this.messages = messages;
    }

    @GetMapping("/goals")
    public String page(Model model) {
        GoalTargets t = goals.current();
        fill(model, plain(t.kcal()), plain(t.protein()), plain(t.carbs()), plain(t.fat()), plain(t.satFatMax()), plain(t.fiber()), null);
        return "app/goals";
    }

    @PostMapping("/goals")
    public String save(@RequestParam(defaultValue = "") String kcal, @RequestParam(defaultValue = "") String protein,
                       @RequestParam(defaultValue = "") String carbs, @RequestParam(defaultValue = "") String fat,
                       @RequestParam(defaultValue = "") String satFatMax, @RequestParam(defaultValue = "") String fiber, Model model) {
        String error = null;
        if (unreadable(kcal) || unreadable(protein) || unreadable(carbs) || unreadable(fat) || unreadable(satFatMax) || unreadable(fiber)) {
            error = messages.get("goal.error.number");
        } else {
            try {
                goals.save(new GoalTargets(Decimals.parse(kcal), Decimals.parse(protein), Decimals.parse(carbs), Decimals.parse(fat), Decimals.parse(satFatMax), Decimals.parse(fiber)));
                return "redirect:/dashboard";
            } catch (GoalRejectedException e) {
                error = messages.get(e.messageKey());
            }
        }
        fill(model, kcal, protein, carbs, fat, satFatMax, fiber, error);
        return "app/goals";
    }

    private static boolean unreadable(String text) {
        return !text.isBlank() && Decimals.parse(text) == null;
    }

    private static void fill(Model model, String kcal, String protein, String carbs, String fat, String satFatMax, String fiber, String error) {
        model.addAttribute("kcal", kcal);
        model.addAttribute("protein", protein);
        model.addAttribute("carbs", carbs);
        model.addAttribute("fat", fat);
        model.addAttribute("satFatMax", satFatMax);
        model.addAttribute("fiber", fiber);
        model.addAttribute("error", error);
    }

    private static String plain(BigDecimal value) {
        return value == null ? "" : value.stripTrailingZeros().toPlainString();
    }
}
