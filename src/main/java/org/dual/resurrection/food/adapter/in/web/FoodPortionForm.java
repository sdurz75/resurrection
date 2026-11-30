package org.dual.resurrection.food.adapter.in.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Il DTO del form delle porzioni (CRUD {@code food-portions}). {@code amount} e' nell'unita' di base del cibo (g o ml). */
public class FoodPortionForm {

    private String id;

    @NotBlank
    private String foodId;

    private String foodName;

    @NotBlank
    @Size(max = 80)
    private String label;

    @NotNull
    @DecimalMin(value = "0", inclusive = false)
    @DecimalMax("100000")
    private BigDecimal amount;

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getFoodId() {
        return foodId;
    }

    public void setFoodId(String foodId) {
        this.foodId = foodId;
    }

    public String getFoodName() {
        return foodName;
    }

    public void setFoodName(String foodName) {
        this.foodName = foodName;
    }

    public String getLabel() {
        return label;
    }

    public void setLabel(String label) {
        this.label = label;
    }

    public BigDecimal getAmount() {
        return amount;
    }

    public void setAmount(BigDecimal amount) {
        this.amount = amount;
    }
}
