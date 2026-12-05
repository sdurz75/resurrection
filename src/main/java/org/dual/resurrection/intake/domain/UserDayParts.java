package org.dual.resurrection.intake.domain;

import java.time.Instant;
import java.time.LocalTime;
import java.util.List;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Le fasce orarie scelte da una persona (una riga per {@code owner_key}); senza riga valgono quelle di configurazione. */
@Entity
@Table(name = "rs_day_parts")
public class UserDayParts {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "morning_from", nullable = false)
    private LocalTime morningFrom;
    @Column(name = "morning_at", nullable = false)
    private LocalTime morningAt;
    @Column(name = "lunch_from", nullable = false)
    private LocalTime lunchFrom;
    @Column(name = "lunch_at", nullable = false)
    private LocalTime lunchAt;
    @Column(name = "afternoon_from", nullable = false)
    private LocalTime afternoonFrom;
    @Column(name = "afternoon_at", nullable = false)
    private LocalTime afternoonAt;
    @Column(name = "evening_from", nullable = false)
    private LocalTime eveningFrom;
    @Column(name = "evening_at", nullable = false)
    private LocalTime eveningAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserDayParts() {
    }

    public UserDayParts(String ownerKey) {
        this.ownerKey = ownerKey;
    }

    public void update(DayParts parts) {
        this.morningFrom = parts.parts().get(0).from();
        this.morningAt = parts.parts().get(0).at();
        this.lunchFrom = parts.parts().get(1).from();
        this.lunchAt = parts.parts().get(1).at();
        this.afternoonFrom = parts.parts().get(2).from();
        this.afternoonAt = parts.parts().get(2).at();
        this.eveningFrom = parts.parts().get(3).from();
        this.eveningAt = parts.parts().get(3).at();
        this.updatedAt = Instant.now();
    }

    /** Le fasce salvate; fallisce con {@code IllegalArgumentException} solo se la riga e' stata alterata a mano (la validazione e' quella di {@code DayParts}). */
    public DayParts parts() {
        return new DayParts(List.of(new DayParts.Part(DayParts.MORNING, morningFrom, morningAt), new DayParts.Part(DayParts.LUNCH, lunchFrom, lunchAt),
                new DayParts.Part(DayParts.AFTERNOON, afternoonFrom, afternoonAt), new DayParts.Part(DayParts.EVENING, eveningFrom, eveningAt)));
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
