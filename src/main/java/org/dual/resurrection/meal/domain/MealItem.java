package org.dual.resurrection.meal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Una voce di un pasto: un cibo e la quantita' nella sua unita' di base (g o ml). */
@Entity
@Table(name = "rs_meal_item")
public class MealItem {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "meal_id", nullable = false)
    private Long mealId;

    @Column(name = "food_id", nullable = false)
    private Long foodId;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Column(nullable = false)
    private int position;

    protected MealItem() {
    }

    public MealItem(Long mealId, Long foodId, BigDecimal quantity, int position) {
        this.mealId = mealId;
        this.foodId = foodId;
        this.quantity = quantity;
        this.position = position;
    }

    public Long getId() {
        return id;
    }

    public Long getMealId() {
        return mealId;
    }

    public Long getFoodId() {
        return foodId;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public int getPosition() {
        return position;
    }
}
