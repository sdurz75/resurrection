package org.dual.resurrection.food.domain;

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

/** Un cibo in anagrafica: valori nutrizionali per 100 g (o 100 ml). Di una persona ({@code owner_key}). */
@Entity
@Table(name = "rs_food")
public class Food {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(nullable = false)
    private String name;

    @Enumerated(EnumType.STRING)
    @Column(name = "basis_unit", nullable = false)
    private FoodUnit unit;

    @Column(name = "kcal_100", nullable = false)
    private BigDecimal kcal100;

    @Column(name = "protein_100", nullable = false)
    private BigDecimal protein100;

    @Column(name = "carbs_100", nullable = false)
    private BigDecimal carbs100;

    @Column(name = "fat_100", nullable = false)
    private BigDecimal fat100;

    @Column(name = "sat_fat_100", nullable = false)
    private BigDecimal satFat100;

    @Column(name = "fiber_100")
    private BigDecimal fiber100;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private FoodSource source;

    @Column(name = "source_url")
    private String sourceUrl;

    @Column(name = "photo_filename")
    private String photoFilename;

    @Column(name = "log_by_weight", nullable = false)
    private boolean logByWeight = true;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected Food() {
    }

    public Food(String ownerKey, String name, FoodUnit unit, Nutrients per100, FoodSource source, String sourceUrl) {
        this.ownerKey = ownerKey;
        this.createdAt = Instant.now();
        update(name, unit, per100, source, sourceUrl);
    }

    public void update(String name, FoodUnit unit, Nutrients per100, FoodSource source, String sourceUrl) {
        this.name = name;
        this.unit = unit;
        this.kcal100 = per100.kcal();
        this.protein100 = per100.protein();
        this.carbs100 = per100.carbs();
        this.fat100 = per100.fat();
        this.satFat100 = per100.satFat();
        this.fiber100 = per100.fiber();
        this.source = source;
        this.sourceUrl = sourceUrl;
        this.updatedAt = Instant.now();
    }

    /** I valori per 100 g/ml. */
    public Nutrients per100() {
        return new Nutrients(kcal100, protein100, carbs100, fat100, satFat100, fiber100);
    }

    /** I nutrienti di {@code quantity} g/ml di questo cibo. */
    public Nutrients forQuantity(BigDecimal quantity) {
        return per100().forQuantity(quantity);
    }

    /** Il nome del file della foto (in {@code IImageStorageService}), o {@code null}. Non fa parte di {@link #update}: modificare i valori non tocca la foto. */
    public String getPhotoFilename() {
        return photoFilename;
    }

    public void setPhotoFilename(String photoFilename) {
        this.photoFilename = photoFilename;
        this.updatedAt = Instant.now();
    }

    /** Se il cibo compare nella scelta a peso del registro; falso = si registra solo con le sue porzioni. Non fa parte di {@link #update}. */
    public boolean isLogByWeight() {
        return logByWeight;
    }

    public void setLogByWeight(boolean logByWeight) {
        this.logByWeight = logByWeight;
        this.updatedAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public String getName() {
        return name;
    }

    public FoodUnit getUnit() {
        return unit;
    }

    public FoodSource getSource() {
        return source;
    }

    public String getSourceUrl() {
        return sourceUrl;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }
}
