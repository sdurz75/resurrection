package org.dual.resurrection.assistant.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import com.trenolab.hexa.core.authz.port.in.IDataScope;
import org.dual.resurrection.assistant.domain.Proposal;
import org.dual.resurrection.assistant.domain.ProposalItem;
import org.dual.resurrection.assistant.domain.ProposalStatus;
import org.dual.resurrection.assistant.port.out.IProposalStore;
import org.springframework.stereotype.Component;

@Component
class JpaProposalStore implements IProposalStore {

    private final ProposalRepository proposals;
    private final ProposalItemRepository items;
    private final IDataScope scope;

    JpaProposalStore(ProposalRepository proposals, ProposalItemRepository items, IDataScope scope) {
        this.proposals = proposals;
        this.items = items;
        this.scope = scope;
    }

    @Override
    public Proposal save(Proposal proposal) {
        return proposals.save(proposal);
    }

    @Override
    public ProposalItem saveItem(ProposalItem item) {
        return items.save(item);
    }

    @Override
    public Optional<Proposal> findById(long id) {
        return proposals.findVisible(id, owner());
    }

    @Override
    public List<Proposal> findPending() {
        return proposals.findPendingVisible(owner());
    }

    @Override
    public List<ProposalItem> items(long proposalId) {
        return items.findByProposalIdOrderByPositionAscIdAsc(proposalId);
    }

    @Override
    public boolean decide(long id, ProposalStatus to) {
        return proposals.decide(id, to, Instant.now(), owner()) == 1;
    }

    @Override
    public void reassignOwner(String from, String to) {
        proposals.reassignOwner(from, to);
    }

    /** Le righe dipendenti (porzioni, voci) se ne vanno con la cascata del database. */
    @Override
    public void deleteByOwner(String owner) {
        proposals.deleteByOwner(owner);
    }

    /**
     * Il diario e' PERSONALE: si legge sempre e solo il proprietario corrente ({@code ownerKey()}), anche per l'amministratore o chi ha {@code data:all}
     * (per cui {@code restrictedTo()} e' vuoto e vedrebbe i dati di tutti sommati ai suoi).
     */
    private String owner() {
        return scope.ownerKey();
    }
}
