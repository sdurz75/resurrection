package org.dual.resurrection.intake.domain;

import java.time.DayOfWeek;
import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Il primo giorno della settimana scelto da una persona (una riga per {@code owner_key}); senza riga vale lunedi'. */
@Entity
@Table(name = "rs_week_start")
public class UserWeekStart {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "first_day", nullable = false)
    private DayOfWeek firstDay;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserWeekStart() {
    }

    public UserWeekStart(String ownerKey) {
        this.ownerKey = ownerKey;
    }

    public void update(DayOfWeek day) {
        this.firstDay = day;
        this.updatedAt = Instant.now();
    }

    public DayOfWeek firstDay() {
        return firstDay;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }
}
