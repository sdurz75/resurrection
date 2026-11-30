package org.dual.resurrection.assistant.adapter.out.persistence;

import java.util.List;
import org.dual.resurrection.assistant.domain.ProposalItem;
import org.springframework.data.jpa.repository.JpaRepository;

/** Package-private: solo {@code JpaProposalStore} lo vede. */
interface ProposalItemRepository extends JpaRepository<ProposalItem, Long> {

    List<ProposalItem> findByProposalIdOrderByPositionAscIdAsc(Long proposalId);
}
