package org.dual.resurrection.intake.port.out;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.FoodShare;
import org.dual.resurrection.intake.domain.Intake;

/** Persistenza dei consumi, ristretta alla persona corrente. */
public interface IIntakeStore {

    Intake save(Intake intake);

    /** I consumi con {@code from <= eaten_at < to} (finestra di istanti: la calcola il servizio nel fuso dell'utente), in ordine di orario. */
    List<Intake> findBetween(Instant from, Instant to);

    Optional<Intake> findById(long id);

    /** I consumi collegati a un cibo ({@code food_id}) con {@code from <= eaten_at < to}, in ordine di orario. */
    List<Intake> findByFoodBetween(long foodId, Instant from, Instant to);

    void delete(Intake intake);

    /** I totali per giorno nella finestra, SOLO dei giorni con registrazioni, in ordine di data; il giorno e' quello di {@code zone} (raggruppa la query). */
    List<DayTotals> totalsByDay(Instant from, Instant to, ZoneId zone);

    /** I cibi con piu' kcal nel periodo (per nome registrato), al massimo {@code limit}. */
    List<FoodShare> topFoods(Instant from, Instant to, int limit);

    /** Gli id dei pasti registrati piu' di recente (dal piu' recente), senza doppioni, al massimo {@code limit}. */
    List<Long> recentMealIds(int limit);

    /** L'ultima registrazione di ciascun cibo preso da solo (non dentro un pasto), dalla piu' recente, al massimo {@code limit}. */
    List<Intake> recentFoodEntries(int limit);

    /** I giorni (di {@code zone}) con registrazioni da {@code from} in poi, dal piu' recente. */
    List<LocalDate> loggedDaysSince(Instant from, ZoneId zone);

    /** Passa a {@code to} le righe di {@code from} (accensione della multiutenza: le righe {@code local} vanno all'amministratore). */
    void reassignOwner(String from, String to);

    /** Cancella le righe di un proprietario (utente cancellato), con le loro dipendenti. */
    void deleteByOwner(String owner);
}
