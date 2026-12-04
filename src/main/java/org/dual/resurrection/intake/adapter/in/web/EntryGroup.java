package org.dual.resurrection.intake.adapter.in.web;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.Intake;

/**
 * Una riga dell'elenco del giorno: un cibo preso da solo, oppure un PASTO (le voci con lo stesso nome di pasto e lo stesso orario, registrate insieme).
 * Un pasto si presenta e si elimina per intero, mai a voci.
 */
public record EntryGroup(List<Intake> items) {

    /** Raggruppa i consumi (in ordine di orario) mantenendo l'ordine: un pasto prende il posto della sua prima voce. */
    public static List<EntryGroup> of(List<Intake> entries) {
        Map<String, List<Intake>> byKey = new LinkedHashMap<>();
        for (Intake entry : entries) {
            String key = entry.getMealName() == null ? "i" + entry.getId() : "m" + entry.getMealName() + "|" + entry.getEatenAt();
            byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(entry);
        }
        return byKey.values().stream().map(EntryGroup::new).toList();
    }

    public Intake first() {
        return items.get(0);
    }

    /** Vero per un pasto (voci con nome di pasto), anche se per ora ha una sola voce. */
    public boolean isMeal() {
        return first().getMealName() != null;
    }

    public Nutrients total() {
        Nutrients sum = Nutrients.ZERO;
        for (Intake item : items) {
            sum = sum.plus(item.nutrients());
        }
        return sum;
    }
}
