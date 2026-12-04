package org.dual.resurrection.intake.port.in;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.Intake;
import org.dual.resurrection.intake.domain.IntakeSource;
import org.dual.resurrection.intake.domain.RecalcPreview;

/**
 * Il registro dei consumi della persona corrente: l'UNICA porta con cui pagina e chat scrivono e leggono i pasti, cosi' la base dati e' la stessa. Il
 * proprietario non e' mai un parametro: lo risolve lo store da {@code IDataScope} (i parametri di una chiamata della chat li sceglie il modello). Un rifiuto
 * atteso e' {@code IntakeRejectedException}.
 */
public interface IIntakeLog {

    /** Registra {@code quantity} (g o ml, l'unita' del cibo) di un cibo; {@code eatenAt} nullo = adesso. Nutrienti calcolati dal codice. */
    Intake logFood(long foodId, BigDecimal quantity, Instant eatenAt, IntakeSource source);

    /** Registra un pasto-scorciatoia: una riga di consumo per voce (quantita' x {@code multiplier}). Tutto o niente. */
    List<Intake> logMeal(long mealId, BigDecimal multiplier, Instant eatenAt, IntakeSource source);

    /**
     * Registra un cibo che NON e' in anagrafica (una stima da foto): {@code per100} sono i valori per 100 g/ml, i nutrienti della quantita' li calcola il
     * codice. {@code mealName} (o {@code null}) raggruppa le voci di uno stesso piatto.
     */
    Intake logCustom(String name, BigDecimal quantity, FoodUnit unit, Nutrients per100, String mealName, Instant eatenAt, IntakeSource source);

    /** I consumi di un giorno, in ordine di orario. */
    List<Intake> day(LocalDate date);

    DayTotals totals(LocalDate date);

    /** Oggi nel fuso dell'app. */
    LocalDate today();

    /** L'ultima registrazione di ciascun cibo preso da solo (non dentro un pasto), dalla piu' recente: le scorciatoie dei cibi, con l'ultima quantita'. */
    List<Intake> recentFoodEntries(int limit);

    /** Gli id dei pasti registrati piu' di recente (dal piu' recente), al massimo {@code limit}: sono le scorciatoie da proporre. */
    List<Long> recentMealIds(int limit);

    /**
     * Registra un cibo in anagrafica come voce di un pasto ({@code mealName} non nullo: stesso nome e stesso orario = stesso pasto) o da solo ({@code null}).
     */
    Intake logFood(long foodId, BigDecimal quantity, String mealName, Instant eatenAt, IntakeSource source);

    /**
     * Elimina un consumo; se fa parte di un pasto (nome di pasto + orario) elimina TUTTO il pasto, perche' un pasto non si cancella a voci.
     * Un id inesistente (o altrui) e' un no-op.
     */
    void delete(long intakeId);

    /**
     * Anteprima del ricalcolo dei consumi di un cibo dal giorno {@code from} al giorno {@code to} (estremi compresi) coi valori ATTUALI del cibo: non scrive nulla. I consumi liberi o con
     * un'unita' diversa da quella del cibo non si ricalcolano e sono contati a parte.
     */
    RecalcPreview previewRecalculation(long foodId, LocalDate from, LocalDate to);

    /** Applica il ricalcolo (stesso criterio dell'anteprima) e restituisce l'esito. Registra solo i nutrienti: quantita', data e pasto non cambiano. */
    RecalcPreview recalculate(long foodId, LocalDate from, LocalDate to);
}
