package org.dual.resurrection.goal.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;

/** Gli obiettivi di una persona (una riga per {@code owner_key}). */
@Entity
@Table(name = "rs_goal")
public class Goal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    private BigDecimal kcal;

    private BigDecimal protein;

    private BigDecimal carbs;

    private BigDecimal fat;

    @Column(name = "sat_fat_max")
    private BigDecimal satFatMax;

    private BigDecimal fiber;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Goal() {
    }

    public Goal(String ownerKey) {
        this.ownerKey = ownerKey;
    }

    public void update(GoalTargets targets) {
        this.kcal = targets.kcal();
        this.protein = targets.protein();
        this.carbs = targets.carbs();
        this.fat = targets.fat();
        this.satFatMax = targets.satFatMax();
        this.fiber = targets.fiber();
        this.updatedAt = Instant.now();
    }

    public GoalTargets targets() {
        return new GoalTargets(kcal, protein, carbs, fat, satFatMax, fiber);
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
