package org.dual.resurrection.intake.domain;

import java.time.Instant;
import java.time.LocalDate;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/**
 * Un giorno del diario che la persona ha segnato incompleto (pasti non registrati): resta nel diario e nelle medie, ma la calibrazione dell'orologio
 * ({@code WatchCalibration}) non lo usa. Una riga per persona e giorno; senza riga il giorno e' completo.
 */
@Entity
@Table(name = "rs_intake_day_flag")
public class IntakeDayFlag {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "local_date", nullable = false)
    private LocalDate localDate;

    @Column(name = "incomplete", nullable = false)
    private boolean incomplete;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected IntakeDayFlag() {
    }

    public IntakeDayFlag(String ownerKey, LocalDate localDate) {
        this.ownerKey = ownerKey;
        this.localDate = localDate;
    }

    public void mark(boolean incomplete) {
        this.incomplete = incomplete;
        this.updatedAt = Instant.now();
    }

    public boolean isIncomplete() {
        return incomplete;
    }

    public LocalDate getLocalDate() {
        return localDate;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }
}
