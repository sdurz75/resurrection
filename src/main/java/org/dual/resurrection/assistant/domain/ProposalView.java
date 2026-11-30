package org.dual.resurrection.assistant.domain;

import java.util.List;
import org.dual.resurrection.food.domain.Nutrients;

/** Una proposta con le sue voci e, se le voci hanno quantita', il totale che verrebbe registrato. */
public record ProposalView(Proposal proposal, List<ProposalItem> items, Nutrients total) {
}
