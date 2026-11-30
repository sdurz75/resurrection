package org.dual.resurrection.food.port.out;

import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.kernel.Paged;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodPortion;

/** Persistenza di cibi e porzioni, ristretta alla persona corrente (le righe altrui sono come inesistenti). */
public interface IFoodStore {

    List<Food> search(String text, int limit);

    Paged<Food> page(String text, int pageIndex, int pageSize);

    Optional<Food> findById(long id);

    Optional<Food> findByName(String name);

    Food save(Food food);

    /** @throws org.dual.resurrection.food.domain.FoodRejectedException se un pasto usa ancora il cibo */
    void delete(Food food);

    List<FoodPortion> portions(long foodId);

    List<FoodPortion> allPortions();

    Optional<FoodPortion> findPortion(long portionId);

    FoodPortion savePortion(FoodPortion portion);

    void deletePortion(FoodPortion portion);

    /** Passa a {@code to} le righe di {@code from} (accensione della multiutenza: le righe {@code local} vanno all'amministratore). */
    void reassignOwner(String from, String to);

    /** Cancella le righe di un proprietario (utente cancellato), con le loro dipendenti. */
    void deleteByOwner(String owner);
}
