package org.dual.resurrection.assistant.port.out;

import java.util.List;
import java.util.Optional;
import org.dual.resurrection.assistant.domain.Proposal;
import org.dual.resurrection.assistant.domain.ProposalItem;
import org.dual.resurrection.assistant.domain.ProposalStatus;

/** Persistenza delle proposte, ristretta alla persona corrente. */
public interface IProposalStore {

    Proposal save(Proposal proposal);

    ProposalItem saveItem(ProposalItem item);

    Optional<Proposal> findById(long id);

    List<Proposal> findPending();

    List<ProposalItem> items(long proposalId);

    /** Porta la proposta da PENDING a {@code to}; falso se non era piu' PENDING (decisa da un'altra richiesta). */
    boolean decide(long id, ProposalStatus to);

    /** Passa a {@code to} le righe di {@code from} (accensione della multiutenza: le righe {@code local} vanno all'amministratore). */
    void reassignOwner(String from, String to);

    /** Cancella le righe di un proprietario (utente cancellato), con le loro dipendenti. */
    void deleteByOwner(String owner);
}
