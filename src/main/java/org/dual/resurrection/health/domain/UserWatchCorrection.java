package org.dual.resurrection.health.domain;

import java.time.Instant;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Come una persona vuole vedere il consumo dell'orologio (una riga per {@code owner_key}); senza riga vale {@link CorrectionMode#CORRECTED}. */
@Entity
@Table(name = "rs_watch_correction")
public class UserWatchCorrection {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Enumerated(EnumType.STRING)
    @Column(name = "mode", nullable = false)
    private CorrectionMode mode;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserWatchCorrection() {
    }

    public UserWatchCorrection(String ownerKey) {
        this.ownerKey = ownerKey;
    }

    public void update(CorrectionMode mode) {
        this.mode = mode;
        this.updatedAt = Instant.now();
    }

    public CorrectionMode mode() {
        return mode;
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }
}
