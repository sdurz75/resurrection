package org.dual.resurrection.assistant.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

/**
 * Una proposta da confermare (dalla chat, in seguito dai suggerimenti): nulla entra in anagrafica o nel registro finche' la persona non accetta. Le voci sono
 * {@code ProposalItem}. {@code eatenAt} e' fissato alla nascita, cosi' una conferma tardiva finisce nel giorno giusto. Di una persona ({@code owner_key}).
 */
@Entity
@Table(name = "rs_proposal")
public class Proposal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "owner_key", nullable = false)
    private String ownerKey;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProposalKind kind;

    @Column(nullable = false)
    private String title;

    @Column(name = "eaten_at")
    private Instant eatenAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProposalStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "decided_at")
    private Instant decidedAt;

    protected Proposal() {
    }

    public Proposal(String ownerKey, ProposalKind kind, String title, Instant eatenAt) {
        this.ownerKey = ownerKey;
        this.kind = kind;
        this.title = title;
        this.eatenAt = eatenAt;
        this.status = ProposalStatus.PENDING;
        this.createdAt = Instant.now();
    }

    public Long getId() {
        return id;
    }

    public String getOwnerKey() {
        return ownerKey;
    }

    public ProposalKind getKind() {
        return kind;
    }

    public String getTitle() {
        return title;
    }

    public Instant getEatenAt() {
        return eatenAt;
    }

    public ProposalStatus getStatus() {
        return status;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getDecidedAt() {
        return decidedAt;
    }
}
