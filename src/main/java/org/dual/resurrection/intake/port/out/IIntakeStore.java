package org.dual.resurrection.intake.port.out;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.intake.domain.DayTotals;
import org.dual.resurrection.intake.domain.FoodShare;
import org.dual.resurrection.intake.domain.Intake;

/** Persistenza dei consumi, ristretta alla persona corrente. */
public interface IIntakeStore {

    Intake save(Intake intake);

    List<Intake> findByDate(LocalDate date);

    List<Intake> findBetween(LocalDate from, LocalDate to);

    Optional<Intake> findById(long id);

    /** I consumi collegati a un cibo ({@code food_id}) dal giorno {@code from} al giorno {@code to}, estremi compresi, in ordine di data. */
    List<Intake> findByFoodBetween(long foodId, LocalDate from, LocalDate to);

    void delete(Intake intake);

    /** I totali per giorno nel periodo, SOLO dei giorni con registrazioni, in ordine di data. */
    List<DayTotals> totalsByDay(LocalDate from, LocalDate to);

    /** I cibi con piu' kcal nel periodo (per nome registrato), al massimo {@code limit}. */
    List<FoodShare> topFoods(LocalDate from, LocalDate to, int limit);

    /** Gli id dei pasti registrati piu' di recente (dal piu' recente), senza doppioni, al massimo {@code limit}. */
    List<Long> recentMealIds(int limit);

    /** L'ultima registrazione di ciascun cibo preso da solo (non dentro un pasto), dalla piu' recente, al massimo {@code limit}. */
    List<Intake> recentFoodEntries(int limit);

    /** I giorni con registrazioni da {@code from} in poi, dal piu' recente. */
    List<LocalDate> loggedDaysSince(LocalDate from);

    /** Passa a {@code to} le righe di {@code from} (accensione della multiutenza: le righe {@code local} vanno all'amministratore). */
    void reassignOwner(String from, String to);

    /** Cancella le righe di un proprietario (utente cancellato), con le loro dipendenti. */
    void deleteByOwner(String owner);
}
