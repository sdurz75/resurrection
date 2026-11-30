package org.dual.resurrection.assistant.port.in;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.assistant.domain.ProposalKind;
import org.dual.resurrection.assistant.domain.ProposalLine;
import org.dual.resurrection.assistant.domain.ProposalView;

/**
 * Le proposte da confermare della persona corrente (proprietario risolto dallo store, mai un parametro). Accettare applica la proposta UNA volta sola: una
 * seconda accettazione, o un'accettazione dopo lo scarto, non crea nulla. Una proposta altrui e' {@code ProposalNotFoundException}.
 */
public interface IProposals {

    /**
     * Deposita una proposta. Se registra qualcosa (INTAKE, o una voce con quantita') e {@code eatenAt} e' nullo, il momento e' quello di adesso, non quello
     * della conferma. Rifiuta ({@code ProposalRejectedException}) voci vuote o non valide; per INTAKE ogni voce deve avere una quantita'. */
    ProposalView propose(ProposalKind kind, String title, Instant eatenAt, List<ProposalLine> lines);

    /** Le proposte da decidere, dalla piu' recente. */
    List<ProposalView> pending();

    Optional<ProposalView> find(long id);

    /**
     * Applica la proposta (crea i cibi, registra i consumi) in una sola transazione. Gia' accettata = nessun effetto; gia' scartata =
     * {@code ProposalConflictException}.
     */
    void accept(long id);

    /** Scarta la proposta. Gia' scartata = nessun effetto; gia' accettata = {@code ProposalConflictException}. */
    void dismiss(long id);
}
