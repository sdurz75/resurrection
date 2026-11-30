package org.dual.resurrection.assistant.adapter.out.persistence;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import org.dual.resurrection.assistant.domain.Proposal;
import org.dual.resurrection.assistant.domain.ProposalStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaProposalStore} lo vede. {@code owner} nullo = nessun filtro. */
interface ProposalRepository extends JpaRepository<Proposal, Long> {

    @Query("select p from Proposal p where p.id = :id and (:owner is null or p.ownerKey = :owner)")
    Optional<Proposal> findVisible(@Param("id") Long id, @Param("owner") String owner);

    @Query("select p from Proposal p where p.status = org.dual.resurrection.assistant.domain.ProposalStatus.PENDING and (:owner is null or p.ownerKey = :owner) "
            + "order by p.createdAt desc, p.id desc")
    List<Proposal> findPendingVisible(@Param("owner") String owner);

    /** Il passaggio da PENDING e' condizionato nel database: due accettazioni concorrenti non applicano due volte. */
    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Proposal p set p.status = :to, p.decidedAt = :now where p.id = :id "
            + "and p.status = org.dual.resurrection.assistant.domain.ProposalStatus.PENDING and (:owner is null or p.ownerKey = :owner)")
    int decide(@Param("id") Long id, @Param("to") ProposalStatus to, @Param("now") Instant now, @Param("owner") String owner);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Proposal e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Proposal e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
