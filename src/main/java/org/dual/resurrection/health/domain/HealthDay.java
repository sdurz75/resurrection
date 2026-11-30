package org.dual.resurrection.health.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

/** I dati di salute di un giorno di una persona. Ogni valore puo' mancare. */
@Entity
@Table(name = "rs_health_day")
public class HealthDay {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "local_date", nullable = false)
    private LocalDate localDate;

    @Column(name = "active_kcal")
    private BigDecimal activeKcal;

    @Column(name = "basal_kcal")
    private BigDecimal basalKcal;

    private Integer steps;

    @Column(name = "weight_kg")
    private BigDecimal weightKg;

    @Column(name = "sleep_total_h")
    private BigDecimal sleepTotalH;

    @Column(name = "sleep_deep_h")
    private BigDecimal sleepDeepH;

    @Column(name = "sleep_rem_h")
    private BigDecimal sleepRemH;

    @Column(name = "sleep_core_h")
    private BigDecimal sleepCoreH;

    @Column(name = "sleep_awake_h")
    private BigDecimal sleepAwakeH;

    @Column(name = "sleep_start")
    private Instant sleepStart;

    @Column(name = "sleep_end")
    private Instant sleepEnd;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    /** {@code null} = decide l'app ({@code DayQuality}); {@code true}/{@code false} = esclusa/inclusa dalla persona. Un import non la tocca. */
    private Boolean excluded;

    @Column(name = "waist_cm")
    private BigDecimal waistCm;

    @Column(name = "resting_hr")
    private BigDecimal restingHr;

    @Column(name = "walking_hr")
    private BigDecimal walkingHr;

    @Column(name = "hrv_ms")
    private BigDecimal hrvMs;

    @Column(name = "vo2_max")
    private BigDecimal vo2Max;

    @Column(name = "resp_rate")
    private BigDecimal respRate;

    @Column(name = "stand_hours")
    private Integer standHours;

    protected HealthDay() {
    }

    public HealthDay(String ownerKey, LocalDate localDate) {
        this.ownerKey = ownerKey;
        this.localDate = localDate;
        this.updatedAt = Instant.now();
    }

    /** Scrive SOLO i valori presenti nell'import: una metrica assente lascia quello salvato. */
    public void merge(DayValues v) {
        if (v.activeKcal() != null) {
            activeKcal = v.activeKcal();
        }
        if (v.basalKcal() != null) {
            basalKcal = v.basalKcal();
        }
        if (v.steps() != null) {
            steps = v.steps();
        }
        if (v.weightKg() != null) {
            weightKg = v.weightKg();
        }
        if (v.standHours() != null) {
            standHours = v.standHours();
        }
        VitalValues vit = v.vitals();
        if (vit != null) {
            waistCm = vit.waistCm() != null ? vit.waistCm() : waistCm;
            restingHr = vit.restingHr() != null ? vit.restingHr() : restingHr;
            walkingHr = vit.walkingHr() != null ? vit.walkingHr() : walkingHr;
            hrvMs = vit.hrvMs() != null ? vit.hrvMs() : hrvMs;
            vo2Max = vit.vo2Max() != null ? vit.vo2Max() : vo2Max;
            respRate = vit.respRate() != null ? vit.respRate() : respRate;
        }
        SleepValues s = v.sleep();
        if (s != null) {
            sleepTotalH = s.totalH();
            sleepDeepH = s.deepH();
            sleepRemH = s.remH();
            sleepCoreH = s.coreH();
            sleepAwakeH = s.awakeH();
            sleepStart = s.start();
            sleepEnd = s.end();
        }
        updatedAt = Instant.now();
    }

    /** L'energia consumata (attiva + a riposo), solo se ci sono entrambe; altrimenti {@code null}: mai un consumo parziale preso per intero. */
    public BigDecimal expenditureKcal() {
        return activeKcal == null || basalKcal == null ? null : activeKcal.add(basalKcal);
    }

    /** La scelta della persona: {@code true} esclusa, {@code false} inclusa, {@code null} automatico. */
    public void setExclusion(Boolean excluded) {
        this.excluded = excluded;
        this.updatedAt = Instant.now();
    }

    public BigDecimal getWaistCm() {
        return waistCm;
    }

    public BigDecimal getRestingHr() {
        return restingHr;
    }

    public BigDecimal getWalkingHr() {
        return walkingHr;
    }

    public BigDecimal getHrvMs() {
        return hrvMs;
    }

    public BigDecimal getVo2Max() {
        return vo2Max;
    }

    public BigDecimal getRespRate() {
        return respRate;
    }

    public Integer getStandHours() {
        return standHours;
    }

    public Boolean getExcluded() {
        return excluded;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public LocalDate getLocalDate() {
        return localDate;
    }

    public BigDecimal getActiveKcal() {
        return activeKcal;
    }

    public BigDecimal getBasalKcal() {
        return basalKcal;
    }

    public Integer getSteps() {
        return steps;
    }

    public BigDecimal getWeightKg() {
        return weightKg;
    }

    public BigDecimal getSleepTotalH() {
        return sleepTotalH;
    }

    public BigDecimal getSleepDeepH() {
        return sleepDeepH;
    }

    public BigDecimal getSleepRemH() {
        return sleepRemH;
    }

    public BigDecimal getSleepCoreH() {
        return sleepCoreH;
    }

    public BigDecimal getSleepAwakeH() {
        return sleepAwakeH;
    }

    public Instant getSleepStart() {
        return sleepStart;
    }

    public Instant getSleepEnd() {
        return sleepEnd;
    }
}
