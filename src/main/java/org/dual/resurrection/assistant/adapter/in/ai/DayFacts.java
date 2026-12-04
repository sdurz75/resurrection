package org.dual.resurrection.assistant.adapter.in.ai;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.goal.domain.GoalTargets;
import org.dual.resurrection.intake.domain.DayTotals;

/**
 * I fatti di un giorno scritti per il modello (inglese): obiettivi, totale registrato e quanto resta. Il «quanto resta» lo calcola il codice: il modello lo
 * riporta com'e'. Usato dal contesto di ogni turno ({@code TrackerTurnContributor}) e da {@code daySummary}.
 */
final class DayFacts {

    private DayFacts() {
    }

    /** Gli obiettivi e, se ce ne sono, quanto resta rispetto al totale del giorno (negativo = oltre; per i tetti, quanto manca al tetto). */
    static String goalsAndRemaining(GoalTargets goals, DayTotals totals) {
        if (goals.isEmpty()) {
            return "The user has no daily goals set (they can set them on the Goals page).";
        }
        Nutrients eaten = totals.total();
        List<String> left = new ArrayList<>();
        add(left, "kcal", goals.kcal(), eaten.kcal(), "");
        add(left, "protein", goals.protein(), eaten.protein(), " g");
        add(left, "carbs", goals.carbs(), eaten.carbs(), " g");
        add(left, "fat (limit)", goals.fat(), eaten.fat(), " g");
        add(left, "saturated fat (limit)", goals.satFatMax(), eaten.satFat(), " g");
        add(left, "fibre", goals.fiber(), eaten.fiber() == null ? BigDecimal.ZERO : eaten.fiber(), " g");
        return "Daily goals: " + TrackerChatToolkit.goalText(goals) + "\nLeft today vs the goals (negative = over): " + String.join(", ", left) + ".";
    }

    /** La data, i totali e il resto del giorno, in un blocco: la nota di sistema di ogni turno. */
    static String note(LocalDate today, GoalTargets goals, DayTotals totals) {
        return "Facts computed by the app for this message (report them as given, do not recompute): today is " + today + " (" + today.getDayOfWeek() + ").\n"
                + "Logged today so far: " + totals.entries() + " entries, " + TrackerChatToolkit.describe(totals.total()) + ".\n" + goalsAndRemaining(goals, totals);
    }

    private static void add(List<String> out, String label, BigDecimal goal, BigDecimal eaten, String unit) {
        if (goal != null) {
            out.add(label + " " + TrackerChatToolkit.plain(goal.subtract(eaten)) + unit);
        }
    }
}
