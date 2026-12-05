package org.dual.resurrection.intake.domain;

import java.time.Instant;
import java.time.ZoneId;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Il fuso orario scelto da una persona (una riga per {@code owner_key}); senza riga vale quello del browser. */
@Entity
@Table(name = "rs_user_zone")
public class UserZoneSetting {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Column(name = "zone_id", nullable = false)
    private String zoneId;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected UserZoneSetting() {
    }

    public UserZoneSetting(String ownerKey) {
        this.ownerKey = ownerKey;
    }

    public void update(ZoneId zone) {
        this.zoneId = zone.getId();
        this.updatedAt = Instant.now();
    }

    public ZoneId zone() {
        return ZoneId.of(zoneId);
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }
}
