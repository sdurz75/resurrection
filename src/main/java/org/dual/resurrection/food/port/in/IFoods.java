package org.dual.resurrection.food.port.in;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.kernel.Paged;
import com.trenolab.hexa.core.storage.domain.UploadedFile;
import org.dual.resurrection.food.domain.Food;
import org.dual.resurrection.food.domain.FoodDraft;
import org.dual.resurrection.food.domain.FoodPortion;

/**
 * L'anagrafica dei cibi della persona corrente (mai un id di proprietario nei parametri: lo risolve lo store da {@code IDataScope}; un cibo altrui e' come
 * inesistente). I valori sono per 100 g/ml. Un rifiuto atteso e' {@code FoodRejectedException}.
 */
public interface IFoods {

    /**
     * I cibi che corrispondono a {@code text} (vuoto = tutti, per nome), al massimo {@code limit}: senza maiuscole ne' accenti e tolleranti ai refusi; prima i
     * nomi che contengono il testo, poi i piu' simili.
     */
    List<Food> search(String text, int limit);

    /** Una pagina di cibi (pagina da 0), filtrati come {@link #search}. */
    Paged<Food> page(String text, int pageIndex, int pageSize);

    Optional<Food> find(long id);

    /** Crea ({@code draft.id()} nullo) o aggiorna. Rifiuta nome vuoto, valori negativi, saturi oltre i grassi e un nome gia' presente. */
    Food save(FoodDraft draft);

    /** Elimina il cibo e le sue porzioni; i consumi gia' registrati restano (sono uno snapshot). Rifiutato se un pasto lo usa; un id inesistente e' un no-op. */
    void delete(long id);

    /**
     * Imposta (o sostituisce) la foto di un cibo della persona. Rifiuta un tipo diverso da jpg/png/webp/gif ({@code FoodRejectedException}) o un file che lo
     * storage non accetta ({@code StorageException} REJECTED); la foto precedente viene eliminata solo a salvataggio riuscito.
     */
    Food setPhoto(long id, UploadedFile upload);

    /** Toglie la foto di un cibo (e il suo file); senza foto e' un no-op. */
    Food removePhoto(long id);

    /** Le porzioni di un cibo; vuoto se il cibo non c'e'. */
    List<FoodPortion> portions(long foodId);

    /** Le porzioni di tutti i cibi della persona, per cibo e quantita'. */
    List<FoodPortion> allPortions();

    Optional<FoodPortion> findPortion(long portionId);

    /** Crea ({@code id} nullo) o aggiorna una porzione di un cibo della persona. */
    FoodPortion savePortion(Long id, long foodId, String label, BigDecimal amount);

    void deletePortion(long portionId);
}
