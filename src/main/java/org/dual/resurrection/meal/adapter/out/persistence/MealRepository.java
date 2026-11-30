package org.dual.resurrection.meal.adapter.out.persistence;

import java.util.List;
import java.util.Optional;
import org.dual.resurrection.meal.domain.Meal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaMealStore} lo vede. {@code owner} nullo = nessun filtro. */
interface MealRepository extends JpaRepository<Meal, Long> {

    @Query("select m from Meal m where (:owner is null or m.ownerKey = :owner) order by lower(m.name), m.id")
    List<Meal> findVisible(@Param("owner") String owner);

    @Query("select m from Meal m where m.id = :id and (:owner is null or m.ownerKey = :owner)")
    Optional<Meal> findVisibleById(@Param("id") Long id, @Param("owner") String owner);

    @Query("select m from Meal m where lower(m.name) = lower(:name) and (:owner is null or m.ownerKey = :owner)")
    List<Meal> findVisibleByName(@Param("name") String name, @Param("owner") String owner);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Meal e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Meal e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
