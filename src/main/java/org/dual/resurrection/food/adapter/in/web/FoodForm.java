package org.dual.resurrection.food.adapter.in.web;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

/** Il DTO del form dei cibi (CRUD {@code foods}). I valori sono per 100 g/ml; il campo {@code unit} e' {@code G} o {@code ML}. */
public class FoodForm {

    private String id;

    @NotBlank
    @Size(max = 160)
    private String name;

    @NotBlank
    private String unit = "G";

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100000")
    private BigDecimal kcal100;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100000")
    private BigDecimal protein100;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100000")
    private BigDecimal carbs100;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100000")
    private BigDecimal fat100;

    @NotNull
    @DecimalMin("0")
    @DecimalMax("100000")
    private BigDecimal satFat100;

    /** Facoltativo: vuoto = non noto. */
    @DecimalMin("0")
    @DecimalMax("100")
    private BigDecimal fiber100;

    @Size(max = 500)
    private String sourceUrl;

    private boolean logByWeight = true;

    public boolean isLogByWeight() {
        return logByWeight;
    }

    public void setLogByWeight(boolean logByWeight) {
        this.logByWeight = logByWeight;
    }

    public String getId() {
        return id;
    }

    public void setId(String id) {
        this.id = id;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUnit() {
        return unit;
    }

    public void setUnit(String unit) {
        this.unit = unit;
    }

    public BigDecimal getKcal100() {
        return kcal100;
    }

    public void setKcal100(BigDecimal kcal100) {
        this.kcal100 = kcal100;
    }

    public BigDecimal getProtein100() {
        return protein100;
    }

    public void setProtein100(BigDecimal protein100) {
        this.protein100 = protein100;
    }

    public BigDecimal getCarbs100() {
        return carbs100;
    }

    public void setCarbs100(BigDecimal carbs100) {
        this.carbs100 = carbs100;
    }

    public BigDecimal getFat100() {
        return fat100;
    }

    public void setFat100(BigDecimal fat100) {
        this.fat100 = fat100;
    }

    public BigDecimal getFiber100() {
        return fiber100;
    }

    public void setFiber100(BigDecimal fiber100) {
        this.fiber100 = fiber100;
    }

    public BigDecimal getSatFat100() {
        return satFat100;
    }

    public void setSatFat100(BigDecimal satFat100) {
        this.satFat100 = satFat100;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public void setSourceUrl(String sourceUrl) {
        this.sourceUrl = sourceUrl;
    }
}
