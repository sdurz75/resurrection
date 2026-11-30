package org.dual.resurrection.meal.adapter.out.persistence;

import java.util.List;
import org.dual.resurrection.meal.domain.MealItem;
import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: solo {@code JpaMealStore} lo vede. */
interface MealItemRepository extends JpaRepository<MealItem, Long> {

    List<MealItem> findByMealIdOrderByPositionAscIdAsc(Long mealId);
}
