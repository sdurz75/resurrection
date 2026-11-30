package org.dual.resurrection.food.adapter.out.persistence;

import java.util.List;
import org.dual.resurrection.food.domain.FoodPortion;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaFoodStore} lo vede. */
interface FoodPortionRepository extends JpaRepository<FoodPortion, Long> {

    List<FoodPortion> findByFoodIdOrderByAmountAscIdAsc(Long foodId);

    @Query("select p from FoodPortion p where exists (select 1 from Food f where f.id = p.foodId and (:owner is null or f.ownerKey = :owner)) order by p.foodId, p.amount, p.id")
    List<FoodPortion> findAllVisible(@Param("owner") String owner);
}
