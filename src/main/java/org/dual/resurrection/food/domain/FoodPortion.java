package org.dual.resurrection.food.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;

/** Una porzione con nome di un cibo («1 fetta»): {@code amount} e' nell'unita' di base del cibo. */
@Entity
@Table(name = "rs_food_portion")
public class FoodPortion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "food_id", nullable = false)
    private Long foodId;

    @Column(nullable = false)
    private String label;

    @Column(nullable = false)
    private BigDecimal amount;

    protected FoodPortion() {
    }

    public FoodPortion(Long foodId, String label, BigDecimal amount) {
        this.foodId = foodId;
        update(label, amount);
    }

    /** Sposta la porzione su un altro cibo. */
    public void moveTo(Long foodId) {
        this.foodId = foodId;
    }

    public void update(String label, BigDecimal amount) {
        this.label = label;
        this.amount = amount;
    }

    public Long getId() {
        return id;
    }

    public Long getFoodId() {
        return foodId;
    }

    public String getLabel() {
        return label;
    }

    public BigDecimal getAmount() {
        return amount;
    }
}
