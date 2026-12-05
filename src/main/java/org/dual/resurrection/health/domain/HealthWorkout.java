package org.dual.resurrection.health.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;

/** Un allenamento di una persona, importato da Apple Health. Il carico (sforzo x minuti) esiste solo se c'e' lo sforzo. */
@Entity
@Table(name = "rs_health_workout")
public class HealthWorkout {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "external_id", nullable = false)
    private String externalId;

    @Column(nullable = false)
    private String name;

    @Column(name = "start_at", nullable = false)
    private Instant startAt;

    @Column(name = "end_at", nullable = false)
    private Instant endAt;

    @Column(name = "duration_min", nullable = false)
    private BigDecimal durationMin;

    @Column(name = "active_kcal")
    private BigDecimal activeKcal;

    @Column(name = "total_kcal")
    private BigDecimal totalKcal;

    @Column(name = "distance_km")
    private BigDecimal distanceKm;

    @Column(name = "avg_hr")
    private BigDecimal avgHr;

    @Column(name = "max_hr")
    private BigDecimal maxHr;

    private BigDecimal effort;

    @Column(name = "effort_by_user", nullable = false)
    private boolean effortByUser;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected HealthWorkout() {
    }

    public HealthWorkout(String ownerKey, String externalId) {
        this.ownerKey = ownerKey;
        this.externalId = externalId;
    }

    /** Si salvano solo istanti assoluti; il giorno e' quello dell'inizio (un allenamento a cavallo della mezzanotte resta nel giorno in cui e' cominciato). */
    public void update(WorkoutValues v) {
        this.name = v.name();
        this.startAt = v.start().toInstant();
        this.endAt = v.end().toInstant();
        this.durationMin = v.durationMin();
        this.activeKcal = v.activeKcal();
        this.totalKcal = v.totalKcal();
        this.distanceKm = v.distanceKm();
        this.avgHr = v.avgHr();
        this.maxHr = v.maxHr();
        this.effort = v.effort();
        this.effortByUser = v.effortByUser();
        this.updatedAt = Instant.now();
    }

    /** Il carico stimato (sforzo x minuti), o {@code null} senza sforzo. */
    public BigDecimal load() {
        return effort == null ? null : effort.multiply(durationMin).setScale(0, RoundingMode.HALF_UP);
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public String getExternalId() {
        return externalId;
    }

    public String getName() {
        return name;
    }

    public Instant getStartAt() {
        return startAt;
    }

    public Instant getEndAt() {
        return endAt;
    }

    /** Il giorno dell'inizio nel fuso dato (quello dell'utente): non e' salvato, si ricava dall'istante {@code start_at}. */
    public LocalDate dateIn(java.time.ZoneId zone) {
        return startAt.atZone(zone).toLocalDate();
    }

    public BigDecimal getDurationMin() {
        return durationMin;
    }

    public BigDecimal getActiveKcal() {
        return activeKcal;
    }

    public BigDecimal getTotalKcal() {
        return totalKcal;
    }

    public BigDecimal getDistanceKm() {
        return distanceKm;
    }

    public BigDecimal getAvgHr() {
        return avgHr;
    }

    public BigDecimal getMaxHr() {
        return maxHr;
    }

    public BigDecimal getEffort() {
        return effort;
    }

    public boolean isEffortByUser() {
        return effortByUser;
    }
}
