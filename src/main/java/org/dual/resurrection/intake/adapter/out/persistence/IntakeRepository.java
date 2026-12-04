package org.dual.resurrection.intake.adapter.out.persistence;

import java.time.LocalDate;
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

    @Query("select i from Intake i where i.localDate = :date and (:owner is null or i.ownerKey = :owner) order by i.eatenAt, i.id")
    List<Intake> findVisibleByDate(@Param("date") LocalDate date, @Param("owner") String owner);

    @Query("select i from Intake i where i.localDate between :from and :to and i.ownerKey = :owner order by i.eatenAt, i.id")
    List<Intake> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to, @Param("owner") String owner);

    @Query("select i from Intake i where i.foodId = :foodId and i.localDate between :from and :to and i.ownerKey = :owner order by i.localDate, i.eatenAt, i.id")
    List<Intake> findByFoodBetween(@Param("foodId") long foodId, @Param("from") LocalDate from, @Param("to") LocalDate to, @Param("owner") String owner);

    @Query("select i from Intake i where i.id = :id and (:owner is null or i.ownerKey = :owner)")
    Optional<Intake> findVisibleById(@Param("id") Long id, @Param("owner") String owner);

    @Query("select new org.dual.resurrection.intake.adapter.out.persistence.DaySum(i.localDate, sum(i.kcal), sum(i.protein), sum(i.carbs), sum(i.fat), "
            + "sum(i.satFat), sum(i.fiber), count(i)) from Intake i where i.ownerKey = :owner and i.localDate between :from and :to group by i.localDate order by i.localDate")
    List<DaySum> totalsByDay(@Param("owner") String owner, @Param("from") LocalDate from, @Param("to") LocalDate to);

    @Query("select new org.dual.resurrection.intake.adapter.out.persistence.FoodSum(i.foodName, sum(i.kcal), count(i)) from Intake i "
            + "where i.ownerKey = :owner and i.localDate between :from and :to group by i.foodName order by sum(i.kcal) desc, i.foodName")
    List<FoodSum> topFoods(@Param("owner") String owner, @Param("from") LocalDate from, @Param("to") LocalDate to, Pageable page);

    @Query("select i.mealId from Intake i where i.ownerKey = :owner and i.mealId is not null group by i.mealId order by max(i.eatenAt) desc, i.mealId desc")
    List<Long> recentMealIds(@Param("owner") String owner, Pageable page);

    @Query("select i from Intake i where i.ownerKey = :owner and i.mealId is null and i.foodId is not null order by i.eatenAt desc, i.id desc")
    List<Intake> recentStandalone(@Param("owner") String owner, Pageable page);

    @Query("select distinct i.localDate from Intake i where i.ownerKey = :owner and i.localDate >= :from order by i.localDate desc")
    List<LocalDate> loggedDaysSince(@Param("owner") String owner, @Param("from") LocalDate from);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Intake e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Intake e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
