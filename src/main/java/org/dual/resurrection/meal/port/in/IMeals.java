package org.dual.resurrection.meal.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.kernel.Paged;
import org.dual.resurrection.meal.domain.Meal;
import org.dual.resurrection.meal.domain.MealDetail;
import org.dual.resurrection.meal.domain.MealSummary;

/** I pasti-scorciatoia della persona corrente (il proprietario lo risolve lo store: mai un id di persona nei parametri). Un rifiuto atteso e' {@code MealRejectedException}. */
public interface IMeals {

    /** I pasti per nome, ciascuno col totale. */
    List<MealSummary> list();

    /** Una pagina dei pasti (indice da 0) il cui nome contiene {@code query}, senza badare a maiuscole e accenti; {@code query} vuota = tutti. Il totale e' quello dei pasti trovati. */
    Paged<MealSummary> search(String query, int pageIndex, int pageSize);

    Optional<Meal> find(long id);

    /** Il pasto con le voci e i totali; vuoto se non c'e'. */
    Optional<MealDetail> detail(long id);

    /** Crea un pasto vuoto; rifiuta un nome vuoto o gia' presente. */
    Meal create(String name);

    void rename(long id, String name);

    /** Elimina il pasto e le sue voci; i consumi gia' registrati restano. Un id inesistente e' un no-op. */
    void delete(long id);

    /** Aggiunge un cibo (della persona) con la quantita' nella sua unita' di base. */
    void addItem(long mealId, long foodId, BigDecimal quantity);

    void removeItem(long itemId);
}
