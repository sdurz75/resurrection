package org.dual.resurrection.intake.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import org.dual.resurrection.food.domain.FoodUnit;
import org.dual.resurrection.food.domain.Nutrients;

/**
 * Un consumo: uno SNAPSHOT di nome del cibo e nutrienti calcolati al momento della registrazione (modificare o cancellare il cibo non riscrive la storia).
 * {@code foodId} e {@code mealId} sono solo riferimenti, nulli se l'origine non c'e' piu'. Di una persona ({@code owner_key}).
 */
@Entity
@Table(name = "rs_intake")
public class Intake {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "eaten_at", nullable = false)
    private Instant eatenAt;

    @Column(name = "food_id")
    private Long foodId;

    @Column(name = "food_name", nullable = false)
    private String foodName;

    @Column(name = "meal_id")
    private Long mealId;

    @Column(name = "meal_name")
    private String mealName;

    @Column(nullable = false)
    private BigDecimal quantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FoodUnit unit;

    @Column(nullable = false)
    private BigDecimal kcal;

    @Column(nullable = false)
    private BigDecimal protein;

    @Column(nullable = false)
    private BigDecimal carbs;

    @Column(nullable = false)
    private BigDecimal fat;

    @Column(name = "sat_fat", nullable = false)
    private BigDecimal satFat;

    @Column
    private BigDecimal fiber;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private IntakeSource source;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected Intake() {
    }

    public Intake(String ownerKey, Instant eatenAt, Long foodId, String foodName, Long mealId, String mealName, BigDecimal quantity,
                  FoodUnit unit, Nutrients nutrients, IntakeSource source) {
        this.ownerKey = ownerKey;
        this.eatenAt = eatenAt;
        this.foodId = foodId;
        this.foodName = foodName;
        this.mealId = mealId;
        this.mealName = mealName;
        this.quantity = quantity;
        this.unit = unit;
        this.kcal = nutrients.kcal();
        this.protein = nutrients.protein();
        this.carbs = nutrients.carbs();
        this.fat = nutrients.fat();
        this.satFat = nutrients.satFat();
        this.fiber = nutrients.fiber();
        this.source = source;
        this.createdAt = Instant.now();
    }

    /** Riscrive i nutrienti con quelli ricalcolati dal cibo (quantita', data, pasto e fonte non cambiano). */
    public void recalculate(Nutrients nutrients) {
        this.kcal = nutrients.kcal();
        this.protein = nutrients.protein();
        this.carbs = nutrients.carbs();
        this.fat = nutrients.fat();
        this.satFat = nutrients.satFat();
        this.fiber = nutrients.fiber();
    }

    /** Cambia la quantita' (e i nutrienti, gia' ricalcolati per quella quantita'); data, orario, pasto e fonte non cambiano. */
    public void changeQuantity(BigDecimal quantity, Nutrients nutrients) {
        this.quantity = quantity;
        recalculate(nutrients);
    }

    public Nutrients nutrients() {
        return new Nutrients(kcal, protein, carbs, fat, satFat, fiber);
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public Instant getEatenAt() {
        return eatenAt;
    }

    /** Il giorno di questa registrazione nel fuso dato (quello dell'utente): non e' salvato, si ricava dall'istante. */
    public LocalDate dateIn(java.time.ZoneId zone) {
        return eatenAt.atZone(zone).toLocalDate();
    }

    public Long getFoodId() {
        return foodId;
    }

    public String getFoodName() {
        return foodName;
    }

    public Long getMealId() {
        return mealId;
    }

    public String getMealName() {
        return mealName;
    }

    public BigDecimal getQuantity() {
        return quantity;
    }

    public FoodUnit getUnit() {
        return unit;
    }

    public IntakeSource getSource() {
        return source;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
