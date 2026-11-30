package org.dual.resurrection.food.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import org.dual.resurrection.food.domain.Food;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaFoodStore} lo vede. {@code owner} nullo = nessun filtro (amministratore, multiutenza spenta). */
interface FoodRepository extends JpaRepository<Food, Long> {

    @Query("select f from Food f where (:owner is null or f.ownerKey = :owner) and lower(f.name) like :pattern escape '\\' order by lower(f.name), f.id")
    Page<Food> search(@Param("owner") String owner, @Param("pattern") String pattern, Pageable pageable);

    /**
     * Ricerca TOLLERANTE (SQL nativo: pg_trgm e unaccent, migrazione {@code food_search}): prima i nomi che contengono tutte le parole cercate, in
     * qualunque ordine, poi i piu' simili (refusi, parole parziali), senza maiuscole ne' accenti; a parita' i nomi piu' corti. Sempre e solo i cibi del
     * proprietario.
     */
    @Query(value = "select f.* from rs_food f, lateral (select coalesce(bool_and(strpos(rs_fold(f.name), w) > 0), false) as all_words "
            + "from unnest(regexp_split_to_array(rs_fold(:text), '[^[:alnum:]]+')) w where w <> '') m "
            + "where f.owner_key = :owner and (m.all_words or word_similarity(rs_fold(:text), rs_fold(f.name)) >= 0.45) "
            + "order by case when m.all_words then 0 else 1 end, word_similarity(rs_fold(:text), rs_fold(f.name)) desc, length(f.name), lower(f.name), f.id "
            + "limit :limit", nativeQuery = true)
    List<Food> searchTolerant(@Param("owner") String owner, @Param("text") String text, @Param("limit") int limit);

    @Query("select f from Food f where f.id = :id and (:owner is null or f.ownerKey = :owner)")
    Optional<Food> findVisible(@Param("id") Long id, @Param("owner") String owner);

    @Query("select f from Food f where lower(f.name) = lower(:name) and (:owner is null or f.ownerKey = :owner)")
    List<Food> findByNameVisible(@Param("name") String name, @Param("owner") String owner);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Food e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Food e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
