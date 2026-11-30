package org.dual.resurrection.meal.port.out;

import java.util.List;
import java.util.Optional;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealItem;

/** Persistenza di pasti e voci, ristretta alla persona corrente. */
public interface IMealStore {

    List<Meal> findAll();

    Optional<Meal> findById(long id);

    Optional<Meal> findByName(String name);

    Meal save(Meal meal);

    void delete(Meal meal);

    List<MealItem> items(long mealId);

    /** Una voce, solo se il suo pasto e' visibile alla persona. */
    Optional<MealItem> findItem(long itemId);

    MealItem saveItem(MealItem item);

    void deleteItem(MealItem item);

    /** Passa a {@code to} le righe di {@code from} (accensione della multiutenza: le righe {@code local} vanno all'amministratore). */
    void reassignOwner(String from, String to);

    /** Cancella le righe di un proprietario (utente cancellato), con le loro dipendenti. */
    void deleteByOwner(String owner);
}
