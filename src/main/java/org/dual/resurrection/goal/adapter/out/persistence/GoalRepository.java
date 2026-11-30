package org.dual.resurrection.goal.adapter.out.persistence;

import java.util.Optional;
import org.dual.resurrection.goal.domain.Goal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Package-private: solo {@code JpaGoalStore} lo vede. */
interface GoalRepository extends JpaRepository<Goal, Long> {

    Optional<Goal> findByOwnerKey(String ownerKey);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("update Goal e set e.ownerKey = :to where e.ownerKey = :from")
    int reassignOwner(@Param("from") String from, @Param("to") String to);

    @Modifying(clearAutomatically = true, flushAutomatically = true)
    @Query("delete from Goal e where e.ownerKey = :owner")
    int deleteByOwner(@Param("owner") String owner);
}
