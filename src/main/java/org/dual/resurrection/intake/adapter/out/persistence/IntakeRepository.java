package org.dual.resurrection.intake.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.intake.domain.Intake;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaIntakeStore} lo vede. {@code owner} nullo = nessun filtro. */
interface IntakeRepository extends JpaRepository<Intake, Long> {

    @Query("select i from Intake i where i.eatenAt >= :from and i.eatenAt < :to and i.ownerKey = :owner order by i.eatenAt, i.id")
    List<Intake> findBetween(@Param("from") Instant from, @Param("to") Instant to, @Param("owner") String owner);

    @Query("select i from Intake i where i.foodId = :foodId and i.eatenAt >= :from and i.eatenAt < :to and i.ownerKey = :owner order by i.eatenAt, i.id")
    List<Intake> findByFoodBetween(@Param("foodId") long foodId, @Param("from") Instant from, @Param("to") Instant to, @Param("owner") String owner);

    @Query("select i from Intake i where i.id = :id and (:owner is null or i.ownerKey = :owner)")
    Optional<Intake> findVisibleById(@Param("id") Long id, @Param("owner") String owner);

    /**
     * I totali per giorno: il giorno e' {@code eaten_at AT TIME ZONE :zone} (il fuso dell'utente, un nome di regione IANA validato da {@code IUserZone}), reso
     * come testo {@code YYYY-MM-DD}. Colonne: giorno, kcal, proteine, carboidrati, grassi, saturi, fibre, numero di righe.
     */
    @Query(value = "select to_char(i.eaten_at at time zone :zone, 'YYYY-MM-DD') as day, sum(i.kcal), sum(i.protein), sum(i.carbs), sum(i.fat), sum(i.sat_fat), "
            + "sum(i.fiber), count(*) from rs_intake i where i.owner_key = :owner and i.eaten_at >= :from and i.eaten_at < :to group by 1 order by 1", nativeQuery = true)
    List<Object[]> totalsByDay(@Param("owner") String owner, @Param("from") Instant from, @Param("to") Instant to, @Param("zone") String zone);

    @Query("select new org.dual.resurrection.intake.adapter.out.persistence.FoodSum(i.foodName, sum(i.kcal), count(i)) from Intake i "
            + "where i.ownerKey = :owner and i.eatenAt >= :from and i.eatenAt < :to group by i.foodName order by sum(i.kcal) desc, i.foodName")
    List<FoodSum> topFoods(@Param("owner") String owner, @Param("from") Instant from, @Param("to") Instant to, Pageable page);

    @Query("select i.mealId from Intake i where i.ownerKey = :owner and i.mealId is not null group by i.mealId order by max(i.eatenAt) desc, i.mealId desc")
    List<Long> recentMealIds(@Param("owner") String owner, Pageable page);

    @Query("select i from Intake i where i.ownerKey = :owner and i.mealId is null and i.foodId is not null order by i.eatenAt desc, i.id desc")
    List<Intake> recentStandalone(@Param("owner") String owner, Pageable page);

    /** I giorni (testo {@code YYYY-MM-DD}, nel fuso {@code zone}) con registrazioni da {@code from}, dal piu' recente. */
    @Query(value = "select distinct to_char(i.eaten_at at time zone :zone, 'YYYY-MM-DD') as day from rs_intake i where i.owner_key = :owner and i.eaten_at >= :from "
            + "order by 1 desc", nativeQuery = true)
    List<String> loggedDaysSince(@Param("owner") String owner, @Param("from") Instant from, @Param("zone") String zone);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Intake e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Intake e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
